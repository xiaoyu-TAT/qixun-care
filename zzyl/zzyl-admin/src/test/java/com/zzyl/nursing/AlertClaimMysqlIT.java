package com.zzyl.nursing;

import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.iot.AlertDeliveryService;
import com.zzyl.nursing.iot.AlertDutyService;
import com.zzyl.nursing.iot.AlertService;
import com.zzyl.nursing.iot.mapper.AlertDutyMapper;
import com.zzyl.nursing.iot.mapper.AlertMapper;
import com.zzyl.nursing.iot.mapper.AlertRuleMapper;
import com.zzyl.nursing.iot.mapper.AlertDeliveryMapper;
import com.zzyl.nursing.iot.mapper.AlertResponseMapper;
import com.zzyl.nursing.iot.AlertResponseService;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.event.TransactionalEventListenerFactory;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.*;

/** 仅在本轮 CI 创建的临时 MySQL 上验证实际映射及行锁，独立连接需要提交才可见。 */
@EnabledIfEnvironmentVariable(named = "ZZYL_CI_RUN", matches = "[0-9a-f]{32}")
class AlertClaimMysqlIT
{
    private final String run = System.getenv("ZZYL_CI_RUN");
    private JdbcTemplate db;
    private TransactionTemplate tx;
    private SqlSessionTemplate session;
    private AlertMapper alerts;

    @BeforeEach
    void connectToCurrentInstance() throws Exception
    {
        String port = System.getenv("ZZYL_DB_PORT");
        String password = System.getenv("ZZYL_DB_PASSWORD");
        assertTrue(port != null && port.matches("[1-9][0-9]{0,4}") && Integer.parseInt(port) <= 65535);
        assertTrue(password != null && !password.isBlank());
        var source = new DriverManagerDataSource("jdbc:mysql://127.0.0.1:" + port + "/zzyl?serverTimezone=Asia/Shanghai",
            "zzyl", password);
        db = new JdbcTemplate(source);
        assertEquals(run, db.queryForObject("select id from ci_instance where database()='zzyl'", String.class));
        tx = new TransactionTemplate(new DataSourceTransactionManager(source));
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(source);
        factory.setMapperLocations(new ClassPathResource("mapper/nursing/AlertMapper.xml"),
            new ClassPathResource("mapper/nursing/AlertDutyMapper.xml"),
            new ClassPathResource("mapper/nursing/AlertRuleMapper.xml"),
            new ClassPathResource("mapper/nursing/AlertResponseMapper.xml"),
            new ClassPathResource("mapper/nursing/AlertDeliveryMapper.xml"));
        session = new SqlSessionTemplate(factory.getObject());
        alerts = session.getMapper(AlertMapper.class);
    }

    private long createAlert(long device)
    {
        String iot = run + "-" + device;
        db.update("insert into alert_data(alert_rule_id,revision,alert_rule_name,period_at,alarm_time,device_id,"
            + "binding_version,iot_id,device_name,product_key,product_name,function_id,function_name,access_location,"
            + "location_type,physical_location_type,device_description,data_value,alert_reason,type) values "
            + "(1,1,'并发接单',now(),now(),?,1,?,'模拟设备','ci','模拟产品','ci','模拟指标','模拟位置',"
            + "0,1,'模拟设备','0','合成记录',1)", device, iot);
        return db.queryForObject("select id from alert_data where iot_id=?", Long.class, iot);
    }

    @Test
    void exactlyOneRecipientClaimsAndFinishes() throws Exception
    {
        long id = createAlert(1);
        int workers = 8;
        for (int i = 1; i <= workers; i++)
        {
            db.update("insert into alert_recipient(alert_id,user_id) values (?,?)", id, i);
        }
        assertEquals(0, alerts.claim(id, 99L));
        verifyEscalation(id);
        var pool = Executors.newFixedThreadPool(workers);
        var ready = new CyclicBarrier(workers);
        try
        {
            List<Future<Integer>> outcomes = new ArrayList<>();
            for (long i = 1; i <= workers; i++)
            {
                long user = i;
                outcomes.add(pool.submit(() -> {
                    ready.await(15, TimeUnit.SECONDS);
                    return alerts.claim(id, user);
                }));
            }
            int winners = 0;
            for (var outcome : outcomes)
            {
                winners += outcome.get(30, TimeUnit.SECONDS);
            }
            assertEquals(1, winners);
            assertTrue(session.getMapper(AlertDeliveryMapper.class).pending(1L).isEmpty());
            long owner = db.queryForObject("select claimed_by from alert_data where id=? and status=2", Long.class, id);
            assertEquals(0, alerts.resolve(id, owner == 1 ? 2L : 1L, "其他接收人", "不能完成"));
            assertEquals(1, alerts.resolve(id, owner, "接单人", "已完成"));
            assertEquals(0, alerts.resolve(id, owner, "接单人", "重复完成"));
        }
        finally
        {
            pool.shutdownNow();
        }
    }

    @Test
    void acceptingHandoverAndFinishingAsOriginalOwnerHaveOneCommittedWinner() throws Exception
    {
        long id = createAlert(2);
        long owner = recipient(id, "甲");
        long target = recipient(id, "乙");
        var delivery = session.getMapper(AlertDeliveryMapper.class);
        try (var events = new AnnotationConfigApplicationContext())
        {
            // 保留真实的提交前监听器，验证跟进时限和待接班提醒也随业务事务一起变更。
            events.registerBean(TransactionalEventListenerFactory.class);
            events.registerBean(AlertDeliveryService.class, () -> new AlertDeliveryService(delivery));
            events.registerBean(AlertDutyService.class, () ->
                new AlertDutyService(session.getMapper(AlertDutyMapper.class), alerts, events, 30));
            events.refresh();
            var duty = events.getBean(AlertDutyService.class);
            var service = new AlertService(session.getMapper(AlertRuleMapper.class), alerts, events);
            tx.executeWithoutResult(s -> service.claim(id, owner));
            tx.executeWithoutResult(s -> duty.offer(id, owner, 0L, target, "合成交班"));
            var offered = duty.detail(id, target, true, false);
            assertTrue(offered.isAwaitingMe());
            assertEquals(owner, offered.getOwnerId());
            assertEquals(1L, offered.getVersion());
            assertEquals(30, db.queryForObject("select timestampdiff(minute,claimed_at,follow_due_at) "
                + "from alert_data where id=?", Integer.class, id));
            String snapshot = "select claimed_by,claimed_at,follow_due_at from alert_data where id=?";
            var firstClaim = db.queryForMap(snapshot, id);
            assertEquals(owner, firstClaim.get("claimed_by"));
            String reminder = "select status from alert_delivery where alert_id=? and user_id=? "
                + "and notify_type=6 and duty_version=1";
            assertEquals(0, db.queryForObject(reminder, Integer.class, id, target));

            var pool = Executors.newFixedThreadPool(2);
            var ready = new CyclicBarrier(2);
            boolean accepted;
            try
            {
                var accept = pool.submit(() -> compete(ready, () -> duty.accept(id, target, 1L)));
                var complete = pool.submit(() -> compete(ready, () -> service.resolve(id, owner, "合成甲", "合成处理")));
                ServiceException rejectedAccept = accept.get(30, TimeUnit.SECONDS);
                ServiceException rejectedComplete = complete.get(30, TimeUnit.SECONDS);
                accepted = rejectedAccept == null;
                assertNotEquals(accepted, rejectedComplete == null);
                var conflict = accepted ? rejectedComplete : rejectedAccept;
                // 接班先提交时，原负责人可能在读归属时发现变化，也可能在条件更新时发现变化。
                if (accepted && Integer.valueOf(403).equals(conflict.getCode()))
                    assertEquals("该报警已由其他员工接单，请返回列表查看进度。", conflict.getMessage());
                else
                {
                    assertNull(conflict.getCode());
                    assertEquals("报警状态已变化，请刷新列表查看。", conflict.getMessage());
                }
            }
            finally
            {
                pool.shutdownNow();
            }

            // 两个事务都已提交或回滚，再从独立连接核对负责人、处理结果、时间线和提醒。
            assertEquals(firstClaim, db.queryForMap(snapshot, id));
            var row = db.queryForMap("select status,owner_id,handover_to,duty_version,processor_id,"
                + "processor_name,processing_time,processing_result from alert_data where id=?", id);
            assertEquals(accepted ? 2 : 1, row.get("status"));
            assertEquals(accepted ? target : owner, row.get("owner_id"));
            assertNull(row.get("handover_to"));
            assertEquals(2L, row.get("duty_version"));
            assertEquals(accepted ? null : owner, row.get("processor_id"));
            assertEquals(accepted ? null : "合成甲", row.get("processor_name"));
            assertEquals(accepted ? null : "合成处理", row.get("processing_result"));
            assertEquals(!accepted, row.get("processing_time") != null);
            var history = db.queryForList("select action_type,actor_id,from_id,to_id,reason from alert_duty_event "
                + "where alert_id=? order by id", id);
            assertEquals(accepted ? 2 : 1, history.size());
            assertEquals("OFFER", history.get(0).get("action_type"));
            assertEquals(owner, history.get(0).get("actor_id"));
            assertEquals("合成交班", history.get(0).get("reason"));
            for (var event : history)
            {
                assertEquals(owner, event.get("from_id"));
                assertEquals(target, event.get("to_id"));
            }
            if (accepted)
            {
                assertEquals("ACCEPT", history.get(1).get("action_type"));
                assertEquals(target, history.get(1).get("actor_id"));
                assertNull(history.get(1).get("reason"));
            }
            assertEquals(2, db.queryForObject(reminder, Integer.class, id, target));
            assertTrue(delivery.pending(target).isEmpty());
        }
    }

    private long recipient(long alert, String suffix)
    {
        String name = "duty-" + run.substring(0, 10) + suffix;
        db.update("insert into sys_user(user_name,nick_name) values(?,?)", name, "合成" + suffix);
        long user = db.queryForObject("select user_id from sys_user where user_name=?", Long.class, name);
        assertEquals(1, db.update("insert into sys_user_role(user_id,role_id) select ?,role_id from sys_role "
            + "where role_key='iot_repair' and status='0' and del_flag='0'", user));
        db.update("insert into alert_recipient(alert_id,user_id) values(?,?)", alert, user);
        assertTrue(alerts.canHandle(user));
        return user;
    }

    private ServiceException compete(CyclicBarrier ready, Runnable action)
    {
        try
        {
            tx.executeWithoutResult(s -> {
                try
                {
                    ready.await(15, TimeUnit.SECONDS);
                }
                catch (Exception failure)
                {
                    throw new IllegalStateException("并发事务未能同时就绪", failure);
                }
                action.run();
            });
            return null;
        }
        catch (ServiceException conflict)
        {
            return conflict;
        }
    }

    private void verifyEscalation(long id) throws Exception
    {
        var responses = session.getMapper(AlertResponseMapper.class);
        var delivery = session.getMapper(AlertDeliveryMapper.class);
        var service = new AlertResponseService(responses, 10);
        var now = LocalDateTime.now(com.zzyl.nursing.iot.IotTime.ZONE).plusDays(1);
        responses.start(id, 10);
        assertTrue(responses.due(now).contains(id));
        delivery.enqueue(id, 1);
        var pool = Executors.newFixedThreadPool(8);
        var ready = new CyclicBarrier(8);
        try
        {
            List<Future<Boolean>> outcomes = new ArrayList<>();
            for (int i = 0; i < 8; i++)
            {
                outcomes.add(pool.submit(() -> {
                    ready.await(15, TimeUnit.SECONDS);
                    return tx.execute(status -> service.escalate(id, now) != null);
                }));
            }
            int winners = 0;
            for (var outcome : outcomes)
                if (outcome.get(30, TimeUnit.SECONDS)) winners++;
            assertEquals(1, winners);
            var pending = delivery.pending(1L);
            assertEquals(1, pending.size());
            assertEquals(4, pending.get(0).getNotifyType());
            assertEquals(id, pending.get(0).getAlertId());
            assertFalse(responses.due(now).contains(id));
        }
        finally
        {
            pool.shutdownNow();
        }
    }
}
