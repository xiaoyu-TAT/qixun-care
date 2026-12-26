package com.zzyl.nursing;

import com.zzyl.nursing.iot.mapper.AlertMapper;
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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.*;

/** 仅在本轮 CI 创建的临时 MySQL 上验证实际映射及行锁，独立连接需要提交才可见。 */
@EnabledIfEnvironmentVariable(named = "ZZYL_CI_RUN", matches = "[0-9a-f]{32}")
class AlertClaimMysqlIT
{
    @Test
    void exactlyOneRecipientClaimsAndFinishes() throws Exception
    {
        String run = System.getenv("ZZYL_CI_RUN");
        String port = System.getenv("ZZYL_DB_PORT");
        assertTrue(port != null && port.matches("[0-9]{1,5}"));
        var source = new DriverManagerDataSource("jdbc:mysql://127.0.0.1:" + port + "/zzyl?serverTimezone=Asia/Shanghai",
            "zzyl", System.getenv("ZZYL_DB_PASSWORD"));
        var db = new JdbcTemplate(source);
        assertEquals(run, db.queryForObject("select id from ci_instance", String.class));
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(source);
        factory.setMapperLocations(new ClassPathResource("mapper/nursing/AlertMapper.xml"),
            new ClassPathResource("mapper/nursing/AlertResponseMapper.xml"),
            new ClassPathResource("mapper/nursing/AlertDeliveryMapper.xml"));
        var session = new SqlSessionTemplate(factory.getObject());
        var alerts = session.getMapper(AlertMapper.class);
        db.update("insert into alert_data(alert_rule_id,revision,alert_rule_name,period_at,alarm_time,device_id,"
            + "binding_version,iot_id,device_name,product_key,product_name,function_id,function_name,access_location,"
            + "location_type,physical_location_type,device_description,data_value,alert_reason,type) values "
            + "(1,1,'并发接单',now(),now(),1,1,?,'模拟设备','ci','模拟产品','ci','模拟指标','模拟位置',"
            + "0,1,'模拟设备','0','合成记录',1)", run);
        long id = db.queryForObject("select id from alert_data where iot_id=?", Long.class, run);
        int workers = 8;
        for (int i = 1; i <= workers; i++)
        {
            db.update("insert into alert_recipient(alert_id,user_id) values (?,?)", id, i);
        }
        assertEquals(0, alerts.claim(id, 99L));
        verifyEscalation(id, session, new TransactionTemplate(new DataSourceTransactionManager(source)));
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

    private void verifyEscalation(long id, SqlSessionTemplate session, TransactionTemplate tx) throws Exception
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
