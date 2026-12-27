package com.zzyl.nursing;

import com.github.pagehelper.PageHelper;
import com.zzyl.common.core.domain.entity.SysUser;
import com.zzyl.common.core.domain.model.LoginUser;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.framework.web.service.PermissionService;
import com.zzyl.nursing.iot.*;
import com.zzyl.nursing.iot.mapper.*;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@SpringJUnitWebConfig(AlertDutyTest.Config.class)
@TestPropertySource(properties = "ZZYL_ALERT_HANDLE_MINUTES=30")
class AlertDutyTest
{
    @TestConfiguration
    @EnableMethodSecurity
    @EnableTransactionManagement
    @Import({ PermissionService.class, AlertController.class, AlertService.class, AlertDeliveryService.class,
              AlertDutyController.class, AlertDutyService.class })
    @MockBean(AlertRuleMapper.class)
    static class Config
    {
        @Bean DataSource dataSource()
        {
            return new DriverManagerDataSource("jdbc:h2:mem:alertDuty;MODE=MySQL;DB_CLOSE_DELAY=-1");
        }

        @Bean DataSourceTransactionManager transactions(DataSource source)
        {
            return new DataSourceTransactionManager(source);
        }

        @Bean SqlSessionTemplate sql(DataSource source) throws Exception
        {
            var factory = new SqlSessionFactoryBean();
            factory.setDataSource(source);
            var paging = new com.github.pagehelper.PageInterceptor();
            var properties = new java.util.Properties();
            properties.setProperty("helperDialect", "mysql");
            paging.setProperties(properties);
            factory.setPlugins(paging);
            factory.setMapperLocations(new ClassPathResource("mapper/nursing/AlertMapper.xml"),
                new ClassPathResource("mapper/nursing/AlertDutyMapper.xml"),
                new ClassPathResource("mapper/nursing/AlertDeliveryMapper.xml"),
                new ClassPathResource("mapper/nursing/AlertResponseMapper.xml"));
            return new SqlSessionTemplate(factory.getObject());
        }

        @Bean AlertDutyMapper duties(SqlSessionTemplate sql) { return sql.getMapper(AlertDutyMapper.class); }
        @Bean AlertMapper alerts(SqlSessionTemplate sql) { return sql.getMapper(AlertMapper.class); }
        @Bean AlertDeliveryMapper delivery(SqlSessionTemplate sql) { return sql.getMapper(AlertDeliveryMapper.class); }
    }

    private static final String LIST = "nursing:alertData:list", HANDLE = "nursing:alertData:handle";
    private static final String SUPERVISE = "nursing:alertData:reassign";
    private static final String DUTY = "/alert-data/duty/43", INBOX = "/alert-data/pageQuery";
    private static final String OFFER = "{\"version\":0,\"targetId\":8,\"reason\":\"交接巡检\"}";
    private static final String V1 = "{\"version\":1}";
    @Autowired private AlertController controller;
    @Autowired private AlertDutyController dutyController;
    @Autowired private AlertDutyService duty;
    @Autowired private AlertService alerts;
    @Autowired private AlertDeliveryService notices;
    @Autowired private DataSourceTransactionManager transactions;
    @Autowired private SqlSessionTemplate sql;
    private JdbcTemplate db;
    private MockMvc mvc;

    @BeforeEach
    void setup()
    {
        mvc = MockMvcBuilders.standaloneSetup(controller, dutyController).setControllerAdvice(new IotExceptionHandler())
            .defaultRequest(get("/").accept("application/json")).build();
        db = new JdbcTemplate(transactions.getDataSource());
        db.execute("drop all objects");
        db.execute("create table alert_data(id bigint primary key, status int, claimed_by bigint, claimed_at timestamp, "
            + "owner_id bigint, handover_to bigint, duty_version bigint default 0, follow_due_at timestamp, followed_at timestamp, "
            + "processor_id bigint, processor_name varchar, processing_time timestamp, processing_result varchar, "
            + "device_id bigint default 1, binding_version int default 1, iot_id varchar, device_name varchar, "
            + "product_key varchar, product_name varchar, function_id varchar, access_location varchar, location_type int, "
            + "physical_location_type int, device_description varchar, data_value varchar, alarm_time timestamp, "
            + "alert_rule_id bigint, alert_rule_name varchar, function_name varchar, alert_reason varchar, type int default 1, "
            + "report_check_in_id bigint, elder_id bigint default 0, create_time timestamp default current_timestamp)");
        db.execute("create table alert_recipient(alert_id bigint, user_id bigint, primary key(alert_id,user_id))");
        db.execute("create table alert_duty_event(id bigint auto_increment primary key, alert_id bigint, action_type varchar, "
            + "actor_id bigint, from_id bigint, to_id bigint, reason varchar, event_time timestamp default current_timestamp)");
        db.execute("create table alert_delivery(id bigint auto_increment primary key, alert_id bigint, user_id bigint, "
            + "notify_type int, duty_version bigint default 0, status int default 0, attempts int default 0, next_retry_at timestamp, "
            + "acknowledged_at timestamp, unique(alert_id,user_id,notify_type,duty_version))");
        db.execute("create table alert_response(alert_id bigint primary key, deadline_at timestamp, escalated_at timestamp)");
        AlertTestAccounts.create(db);
        db.update("insert into alert_data(id,status,alarm_time) values(43,0,'2026-11-01 08:00:00')");
        db.update("insert into alert_recipient values(43,1),(43,7),(43,8),(43,10)");
        login(7, LIST, HANDLE);
    }

    @AfterEach
    void clear()
    {
        SecurityContextHolder.clearContext();
        PageHelper.clearPage();
    }

    private void login(long id, String... permissions)
    {
        SysUser user = new SysUser(id);
        user.setUserName("员工" + id);
        var login = new LoginUser(id, 1L, user, Set.of(permissions));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(login, null));
    }

    private ResultActions write(String action, String body, int code) throws Exception
    {
        return mvc.perform(put(DUTY + "/" + action).contentType("application/json").content(body))
            .andExpect(jsonPath("$.code").value(code));
    }

    @Test
    void confirmationTransfersDutyOnlyAndPreservesOriginalStatistics() throws Exception
    {
        alerts.claim(43L, 7L);
        var first = db.queryForMap("select claimed_by,claimed_at,follow_due_at from alert_data");
        assertNotNull(first.get("follow_due_at"));
        mvc.perform(get(DUTY)).andExpect(jsonPath("$.data.candidates.length()").value(2));
        write("offer", OFFER, 200);
        assertEquals(6, notices.pending(8L).get(0).getNotifyType());
        mvc.perform(get(INBOX).param("mine","true")).andExpect(jsonPath("$.total").value(1));
        login(8, LIST, HANDLE);
        mvc.perform(get(INBOX).param("mine","true").param("user","7")).andExpect(jsonPath("$.total").value(0));
        mvc.perform(get(INBOX).param("awaitingMe","true")).andExpect(jsonPath("$.total").value(1));
        assertThrows(ServiceException.class, () -> alerts.resolve(43L, 8L, "乙", "提前完成"));
        write("accept", V1, 200);
        assertTrue(notices.pending(8L).isEmpty());
        assertThrows(ServiceException.class, () -> alerts.resolve(43L, 7L, "甲", "旧负责人"));
        mvc.perform(get(INBOX).param("mine","true")).andExpect(jsonPath("$.rows[0].ownedByMe").value(true))
            .andExpect(jsonPath("$.rows[0].claimedByMe").value(false)).andExpect(jsonPath("$.rows[0].handlingSeconds").isNumber());
        alerts.resolve(43L, 8L, "乙", "已检查");
        assertEquals(first, db.queryForMap("select claimed_by,claimed_at,follow_due_at from alert_data"));
        assertEquals(8L, db.queryForObject("select processor_id from alert_data", Long.class));
        mvc.perform(get(DUTY)).andExpect(jsonPath("$.data.timeline[*].action").value(
            contains("CREATED","CLAIMED","OFFER","ACCEPT","RESOLVED")));
        mvc.perform(get(INBOX).param("mine","true")).andExpect(jsonPath("$.total").value(0));
        var now = LocalDateTime.now().plusMinutes(5);
        var stat = sql.getMapper(AlertResponseMapper.class).daily(7L, now.minusDays(1), now).get(0);
        assertEquals(1, stat.getTotal());
        assertEquals(1, stat.getHandlingCount());
        assertEquals(1, stat.getResponseCount());
    }

    @Test
    void withdrawAndReofferCannotReuseTheEarlierConfirmationOrAcknowledgement() throws Exception
    {
        alerts.claim(43L, 7L);
        write("offer", OFFER, 200);
        var first = notices.pending(8L).get(0).getId();
        notices.acknowledge(8L, List.of(first));
        login(8, LIST, HANDLE);
        write("withdraw", V1, 403);
        login(7, LIST, HANDLE);
        write("withdraw", V1, 200);
        write("offer", OFFER.replace("\"version\":0", "\"version\":2"), 200);
        login(8, LIST, HANDLE);
        assertNotEquals(first, notices.pending(8L).get(0).getId());
        write("accept", V1, 500);
        db.update("update sys_user set status='1' where user_id=8");
        write("accept", "{\"version\":3}", 403);
        assertEquals(7L, db.queryForObject("select owner_id from alert_data", Long.class));
        assertEquals(List.of("OFFER","WITHDRAW","OFFER"), db.queryForList(
            "select action_type from alert_duty_event order by id", String.class));
    }

    @Test
    void supervisorMustBeAnOriginalRecipientAndCanOnlyReplaceInvalidOwnerWithReason() throws Exception
    {
        alerts.claim(43L, 7L);
        write("offer", OFFER.replace(":8,", ":9,"), 500);
        write("offer", OFFER.replace(":8,", ":10,"), 500);
        write("offer", OFFER.replace(":8,", ":7,"), 500);
        login(8, LIST);
        write("accept", V1, 403);
        write("reassign", OFFER, 403);
        login(9, LIST, SUPERVISE);
        mvc.perform(get(DUTY)).andExpect(jsonPath("$.code").value(403));
        write("reassign", OFFER, 403);
        login(1, LIST, SUPERVISE);
        write("reassign", OFFER, 500);
        db.update("delete from sys_user_role where user_id=7");
        write("reassign", OFFER.replace("交接巡检"," "), 500);
        write("reassign", OFFER, 200);
        assertEquals(8L, db.queryForObject("select owner_id from alert_data", Long.class));
        assertEquals(7, notices.pending(8L).get(0).getNotifyType());
        assertEquals(1, db.queryForObject("select count(*) from alert_duty_event where actor_id=1 "
            + "and from_id=7 and to_id=8 and action_type='REASSIGN' and reason='交接巡检'", Integer.class));
        assertEquals(4, db.queryForObject("select count(*) from alert_recipient", Integer.class));
    }

    @Test
    void consecutiveSeriesUsesOnlyReceivedEventsAndCannotCrossABindingOrGap() throws Exception
    {
        db.update("insert into alert_data(id,status,alarm_time,binding_version) values "
            + "(44,2,'2026-11-01 08:30:00',1),(45,1,'2026-11-01 09:00:00',1),(46,0,'2026-11-01 09:30:01',1),"
            + "(47,0,'2026-11-01 08:01:00',2),(48,0,'2026-11-01 09:20:00',1),(49,0,'2026-11-01 08:02:00',1)");
        db.update("update alert_data set device_id=2 where id=49");
        db.update("insert into alert_recipient values(44,7),(45,7),(46,7),(47,7),(48,8),(49,7)");
        mvc.perform(get(INBOX).param("seriesOf","44")).andExpect(jsonPath("$.rows[*].id").value(contains(45,44,43)));
        mvc.perform(get(INBOX).param("seriesOf","44").param("pageNum","2").param("pageSize","2"))
            .andExpect(jsonPath("$.total").value(3)).andExpect(jsonPath("$.rows[*].id").value(contains(43)));
        mvc.perform(get(INBOX).param("seriesOf","48")).andExpect(jsonPath("$.total").value(0));
        mvc.perform(get(INBOX)).andExpect(jsonPath("$.total").value(6));
    }
    @Test
    void acceptanceAndOwnerCompletionHaveOneCommittedWinner() throws Exception
    {
        alerts.claim(43L, 7L);
        write("offer", OFFER, 200);
        var pool = Executors.newFixedThreadPool(2);
        var start = new CyclicBarrier(2);
        try
        {
            var accept = pool.submit(() -> {
                login(8, LIST, HANDLE);
                start.await(5, TimeUnit.SECONDS);
                try
                {
                    var result = mvc.perform(put(DUTY + "/accept").contentType("application/json").content(V1)).andReturn();
                    if (result.getResolvedException() == null) return true;
                    assertEquals(ServiceException.class, result.getResolvedException().getClass());
                    return false;
                }
                finally
                {
                    SecurityContextHolder.clearContext();
                }
            });
            var finish = pool.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                try
                {
                    alerts.resolve(43L, 7L, "甲", "完成");
                    return true;
                }
                catch (ServiceException conflict)
                {
                    assertTrue(conflict.getMessage().contains("状态已变化") || Integer.valueOf(403).equals(conflict.getCode()));
                    return false;
                }
            });
            boolean accepted = accept.get(10, TimeUnit.SECONDS);
            assertNotEquals(accepted, finish.get(10, TimeUnit.SECONDS));
            var row = db.queryForMap("select * from alert_data");
            assertEquals(accepted ? 2 : 1, row.get("status"));
            assertEquals(accepted ? 8L : 7L, row.get("owner_id"));
            assertEquals(7L, row.get("claimed_by"));
            assertEquals(accepted ? null : 7L, row.get("processor_id"));
            assertNull(row.get("handover_to"));
            assertTrue(notices.pending(8L).isEmpty());
            assertEquals(accepted ? 1 : 0, db.queryForObject(
                "select count(*) from alert_duty_event where action_type='ACCEPT'", Integer.class));
        }
        finally
        {
            pool.shutdownNow();
        }
    }

    @Test
    void handlingDeadlineHasOneFollowUpEvenAfterHandoverAndConcurrentDispatch() throws Exception
    {
        alerts.claim(43L, 7L);
        LocalDateTime deadline = db.queryForObject("select follow_due_at from alert_data", LocalDateTime.class);
        assertEquals(db.queryForObject("select claimed_at from alert_data", LocalDateTime.class).plusMinutes(30), deadline);
        write("offer", OFFER, 200);
        login(8, LIST, HANDLE);
        write("accept", V1, 200);
        assertTrue(duty.due(deadline.minusSeconds(1)).isEmpty());
        assertEquals(List.of(43L), duty.due(deadline));
        new TransactionTemplate(transactions).executeWithoutResult(tx -> {
            duty.follow(43L, deadline);
            tx.setRollbackOnly();
        });
        assertTrue(notices.pending(8L).isEmpty());
        assertEquals(List.of(43L), duty.due(deadline));
        var pool = Executors.newFixedThreadPool(4);
        var start = new CyclicBarrier(4);
        try
        {
            java.util.concurrent.Callable<Void> follow = () -> {
                start.await(5, TimeUnit.SECONDS);
                duty.follow(43L, deadline);
                return null;
            };
            for (var result : pool.invokeAll(java.util.Collections.nCopies(4, follow))) result.get();
        }
        finally
        {
            pool.shutdownNow();
        }
        assertTrue(duty.due(deadline.plusDays(1)).isEmpty());
        assertEquals(1, db.queryForObject("select count(*) from alert_duty_event where action_type='FOLLOW'", Integer.class));
        assertEquals(5, notices.pending(1L).get(0).getNotifyType());
        assertEquals(5, notices.pending(8L).get(0).getNotifyType());
        assertTrue(notices.pending(7L).isEmpty());
        assertEquals(2, db.queryForObject("select status from alert_data", Integer.class));
        alerts.resolve(43L, 8L, "乙", "完成");
        assertTrue(notices.pending(1L).isEmpty());
        assertTrue(notices.pending(8L).isEmpty());
        assertEquals(0, db.queryForObject("select count(*) from alert_delivery where status=0", Integer.class));
    }

    @Test
    void rolledBackTransferLeavesNoTraceOrNoticeAndRestoresEarlierOwnership()
    {
        alerts.claim(43L, 7L);
        new TransactionTemplate(transactions).executeWithoutResult(tx -> {
            duty.offer(43L, 7L, 0L, 8L, "交接");
            duty.accept(43L, 8L, 1L);
            tx.setRollbackOnly();
        });
        assertEquals(7L, db.queryForObject("select owner_id from alert_data", Long.class));
        assertEquals(0L, db.queryForObject("select duty_version from alert_data", Long.class));
        assertEquals(0, db.queryForObject("select count(*) from alert_delivery", Integer.class));
        assertEquals(0, db.queryForObject("select count(*) from alert_duty_event", Integer.class));
    }

    @Test
    void legacyOwnerCanCompleteWithoutInventingHistoricalDeadlinesAndDisabledTimerDoesNothing() throws Exception
    {
        db.update("update alert_data set status=2,claimed_by=7,claimed_at=timestampadd(minute,-5,current_timestamp)");
        var disabled = new AlertDutyService(sql.getMapper(AlertDutyMapper.class), sql.getMapper(AlertMapper.class), e -> {}, 0);
        var record = new AlertRecord();
        record.setId(43L);
        disabled.start(new AlertChange(record, List.of(7L), AlertChange.CLAIMED));
        assertNull(db.queryForObject("select follow_due_at from alert_data", Object.class));
        mvc.perform(get(INBOX).param("mine","true")).andExpect(jsonPath("$.rows[0].ownedByMe").value(true));
        mvc.perform(get(INBOX).param("overdue","true")).andExpect(jsonPath("$.total").value(0));
        assertTrue(duty.due(LocalDateTime.now().plusDays(1)).isEmpty());
        alerts.resolve(43L, 7L, "甲", "已完成");
        assertNull(db.queryForObject("select follow_due_at from alert_data", Object.class));
        assertEquals(0, db.queryForObject("select count(*) from alert_duty_event", Integer.class));
    }

    @Test
    void overdueFilterAndDisabledOwnerReassignmentCancelPendingOfferAndStopAfterCompletion() throws Exception
    {
        alerts.claim(43L, 7L);
        write("offer", OFFER, 200);
        db.update("update alert_data set follow_due_at=current_timestamp");
        mvc.perform(get(INBOX).param("overdue","true")).andExpect(jsonPath("$.rows[0].overdue").value(true));
        db.update("update sys_user set del_flag='2' where user_id=7");
        login(1, LIST, SUPERVISE);
        mvc.perform(get(DUTY)).andExpect(jsonPath("$.data.ownerValid").value(false));
        write("reassign", OFFER.replace("\"version\":0", "\"version\":1"), 200);
        assertEquals(1, notices.pending(8L).size());
        assertEquals(7, notices.pending(8L).get(0).getNotifyType());
        login(8, LIST, HANDLE);
        write("accept", V1, 500);
        alerts.resolve(43L, 8L, "乙", "处理完成");
        duty.follow(43L, LocalDateTime.now().plusDays(1));
        assertNull(db.queryForObject("select followed_at from alert_data", Object.class));
        assertTrue(notices.pending(8L).isEmpty());
    }

    @Test
    void revokedHandlerCannotUseAnOldSessionToFinishOrUndoTheHandover() throws Exception
    {
        alerts.claim(43L, 7L);
        write("offer", OFFER, 200);
        db.update("update sys_user set status='1' where user_id=7");
        var denied = assertThrows(ServiceException.class, () -> alerts.resolve(43L, 7L, "甲", "失效完成"));
        assertEquals(403, denied.getCode());
        write("withdraw", V1, 403);
        assertEquals(8L, db.queryForObject("select handover_to from alert_data", Long.class));
    }

    @Test
    void dueQueueSkipsRecordsWithoutAnyEligibleReceiver()
    {
        alerts.claim(43L, 7L);
        db.update("delete from alert_recipient where user_id=1");
        db.update("delete from sys_user_role where user_id=7");
        assertTrue(duty.due(LocalDateTime.now().plusDays(1)).isEmpty());
    }
}
