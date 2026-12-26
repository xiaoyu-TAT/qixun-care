package com.zzyl.nursing;

import com.zzyl.nursing.iot.AlertChange;
import com.zzyl.nursing.iot.AlertDeliveryService;
import com.zzyl.nursing.iot.AlertRecord;
import com.zzyl.nursing.iot.AlertResponseService;
import com.zzyl.nursing.iot.mapper.AlertResponseMapper;
import com.zzyl.nursing.iot.mapper.AlertDeliveryMapper;
import java.time.LocalDateTime;
import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.*;

@SpringJUnitConfig(AlertResponseTest.Config.class)
class AlertResponseTest
{
    @Configuration
    @EnableTransactionManagement
    static class Config
    {
        @Bean
        DataSource source()
        {
            return new DriverManagerDataSource("jdbc:h2:mem:alertResponse;MODE=MySQL;DB_CLOSE_DELAY=-1");
        }

        @Bean
        DataSourceTransactionManager transactions(DataSource source)
        {
            return new DataSourceTransactionManager(source);
        }

        @Bean
        AlertResponseMapper mapper(DataSource source) throws Exception
        {
            var factory = new SqlSessionFactoryBean();
            factory.setDataSource(source);
            factory.setMapperLocations(new ClassPathResource("mapper/nursing/AlertResponseMapper.xml"));
            return new SqlSessionTemplate(factory.getObject()).getMapper(AlertResponseMapper.class);
        }

        @Bean
        AlertResponseService response(AlertResponseMapper mapper)
        {
            return new AlertResponseService(mapper, 10);
        }

        @Bean
        AlertDeliveryMapper deliveryMapper(DataSource source) throws Exception
        {
            var factory = new SqlSessionFactoryBean();
            factory.setDataSource(source);
            factory.setMapperLocations(new ClassPathResource("mapper/nursing/AlertDeliveryMapper.xml"));
            return new SqlSessionTemplate(factory.getObject()).getMapper(AlertDeliveryMapper.class);
        }

        @Bean
        AlertDeliveryService delivery(AlertDeliveryMapper mapper)
        {
            return new AlertDeliveryService(mapper);
        }
    }

    private final LocalDateTime created = LocalDateTime.of(2026, 1, 1, 23, 55);
    @Autowired private DataSourceTransactionManager transactions;
    @Autowired private AlertResponseMapper mapper;
    @Autowired private AlertResponseService service;
    @Autowired private AlertDeliveryMapper delivery;
    @Autowired private AlertDeliveryService notifications;
    @Autowired private ApplicationEventPublisher events;
    private JdbcTemplate db;

    @BeforeEach
    void setup()
    {
        db = new JdbcTemplate(transactions.getDataSource());
        db.execute("drop all objects");
        db.execute("create table alert_data (id bigint primary key, status int, type int, create_time timestamp, "
            + "alarm_time timestamp, claimed_at timestamp, processing_time timestamp)");
        db.execute("create table alert_recipient (alert_id bigint, user_id bigint, primary key(alert_id,user_id))");
        db.execute("create table sys_user(user_id bigint primary key, status char(1), del_flag char(1))");
        db.update("insert into sys_user values (1,'0','0'),(7,'0','0'),(8,'0','0')");
        db.execute("create table alert_response (alert_id bigint primary key, deadline_at timestamp, escalated_at timestamp)");
        db.execute("create table alert_delivery (id bigint auto_increment primary key, alert_id bigint, user_id bigint, "
            + "notify_type int, status int default 0, attempts int default 0, next_retry_at timestamp, "
            + "acknowledged_at timestamp, unique(alert_id,user_id,notify_type))");
        db.update("insert into alert_data (id,status,type,create_time,alarm_time) values(43,0,1,?,?),(44,0,0,?,?)",
            created, created.minusMinutes(4), created.minusDays(3), created.minusDays(3));
        db.update("insert into alert_recipient values(43,7),(43,1),(44,7)");
    }

    private AlertChange change(int kind)
    {
        AlertRecord record = new AlertRecord();
        record.setId(43L);
        record.setType(1);
        return new AlertChange(record, List.of(7L, 1L), kind);
    }

    private void publish(int kind)
    {
        new TransactionTemplate(transactions).executeWithoutResult(tx -> events.publishEvent(change(kind)));
    }

    @Test
    void deadlineStartsAtCreationAndDoesNotRetroactivelyIncludeOldOrClaimedRecords()
    {
        publish(AlertChange.CREATED);
        assertEquals(List.of(), mapper.due(created.plusMinutes(10).minusSeconds(1)));
        assertEquals(List.of(43L), mapper.due(created.plusMinutes(10)));
        db.update("update alert_data set status=2, claimed_at=? where id=43", created.plusMinutes(11));
        assertTrue(mapper.due(created.plusDays(1)).isEmpty());
        db.update("update alert_data set status=1 where id=43");
        assertTrue(mapper.due(created.plusDays(1)).isEmpty());
    }

    @Test
    void rolledBackOrDisabledTimersDoNotScheduleEscalation()
    {
        new TransactionTemplate(transactions).executeWithoutResult(tx -> {
            events.publishEvent(change(AlertChange.CREATED));
            tx.setRollbackOnly();
        });
        new AlertResponseService(mapper, 0).track(change(AlertChange.CREATED));
        assertEquals(0, db.queryForObject("select count(*) from alert_response", Integer.class));
    }

    @Test
    void rollbackDoesNotDeliverAndClaimStopsAllOutstandingNotifications()
    {
        new TransactionTemplate(transactions).executeWithoutResult(tx -> {
            events.publishEvent(change(AlertChange.CREATED));
            tx.setRollbackOnly();
        });
        assertEquals(0, db.queryForObject("select count(*) from alert_delivery", Integer.class));
        publish(AlertChange.CREATED);
        assertEquals(List.of(1L, 7L), db.queryForList(
            "select user_id from alert_delivery where alert_id=43 and status=0 and notify_type=1 order by user_id", Long.class));
        db.update("update alert_delivery set status=1, acknowledged_at=now() where user_id=7");
        publish(AlertChange.CLAIMED);
        assertEquals(List.of(2, 1), db.queryForList("select status from alert_delivery order by user_id", Integer.class));
    }

    @Test
    void browserReceiptIsIdempotentAndCannotClaimOrAcknowledgeAnotherUsersNotice()
    {
        publish(AlertChange.CREATED);
        assertTrue(delivery.pending(8L).isEmpty());
        var notices = delivery.pending(7L);
        assertEquals(1, notices.size());
        assertEquals(43L, notices.get(0).getAlertId());
        assertEquals(1, notices.get(0).getNotifyType());
        Long id = notices.get(0).getId();
        assertEquals(0, delivery.acknowledge(8L, List.of(id)));
        db.update("update alert_delivery set status=3 where id=?", id);
        assertEquals(1, delivery.pending(7L).size());
        assertEquals(1, delivery.acknowledge(7L, List.of(id)));
        assertEquals(0, delivery.acknowledge(7L, List.of(id)));
        assertTrue(delivery.pending(7L).isEmpty());
        assertEquals(1, delivery.pending(1L).size());
        assertEquals(0, db.queryForObject("select status from alert_data where id=43", Integer.class));
        db.update("update sys_user set status='1' where user_id=1");
        assertTrue(delivery.pending(1L).isEmpty());
        db.update("update sys_user set status='0', del_flag='2' where user_id=1");
        assertTrue(delivery.pending(1L).isEmpty());
    }

    @Test
    void eachRetryHasOneOwnerAndTheFourthFailedRetryStopsAutomaticSends()
    {
        publish(AlertChange.CREATED);
        db.update("update alert_delivery set next_retry_at=? where user_id=7", created);
        db.update("update alert_delivery set status=1 where user_id=1");
        LocalDateTime now = created;
        for (int delay : new int[]{ 2, 4, 8, 16 })
        {
            var candidate = delivery.due(now).get(0);
            var notice = notifications.reserve(candidate, now);
            assertEquals(43L, notice.getAlertId());
            assertEquals(7L, notice.getUserId());
            assertNull(notifications.reserve(candidate, now));
            now = now.plusMinutes(delay);
            assertTrue(delivery.due(now.minusSeconds(1)).isEmpty());
        }
        assertNull(notifications.reserve(delivery.due(now).get(0), now));
        assertTrue(delivery.due(now.plusDays(1)).isEmpty());
        assertEquals(3, db.queryForObject("select status from alert_delivery where user_id=7", Integer.class));
        assertEquals(1, delivery.pending(7L).size());
    }

    @Test
    void losingReceiverOrCurrentAccountStopsScheduledDelivery()
    {
        publish(AlertChange.CREATED);
        db.update("update alert_delivery set next_retry_at=?", created);
        var candidates = delivery.due(created);
        assertEquals(2, candidates.size());
        db.update("update sys_user set status='1' where user_id=7");
        db.update("delete from alert_recipient where user_id=1");
        for (var item : candidates) assertNull(notifications.reserve(item, created));
        assertTrue(delivery.due(created.plusDays(5)).isEmpty());
    }

    @Test
    void onlyARecipientCanRequeueAnActiveFailureOnceAndNoStaffDetailsLeaveTheServer() throws Exception
    {
        publish(AlertChange.CREATED);
        db.update("update alert_delivery set status=3, attempts=4 where user_id=7");
        var failures = notifications.failed(1L);
        assertEquals(1, failures.size());
        var failure = failures.get(0);
        assertEquals("其他收件人", failure.getReceiver());
        assertNull(failure.getUserId());
        assertTrue(notifications.failed(8L).isEmpty());
        assertThrows(com.zzyl.common.exception.ServiceException.class, () -> notifications.retry(8L, failure.getId()));
        notifications.retry(1L, failure.getId());
        assertTrue(notifications.failed(1L).isEmpty());
        assertThrows(com.zzyl.common.exception.ServiceException.class, () -> notifications.retry(1L, failure.getId()));
        assertEquals(0, db.queryForObject("select attempts from alert_delivery where user_id=7", Integer.class));
        db.update("update alert_delivery set status=3 where user_id=7");
        db.update("update sys_user set status='1' where user_id=7");
        assertTrue(notifications.failed(1L).isEmpty());
        assertThrows(com.zzyl.common.exception.ServiceException.class, () -> notifications.retry(1L, failure.getId()));
        db.update("update sys_user set status='0' where user_id=7");
        db.update("update alert_data set status=2 where id=43");
        assertTrue(notifications.failed(1L).isEmpty());
        assertThrows(com.zzyl.common.exception.ServiceException.class, () -> notifications.retry(1L, failure.getId()));
    }

    @Test
    void concurrentEscalationKeepsOneNewNoticeOnlyForTheOriginalAdministrator() throws Exception
    {
        publish(AlertChange.CREATED);
        var due = created.plusMinutes(10);
        assertNull(service.escalate(43L, due.minusSeconds(1)));
        var pool = java.util.concurrent.Executors.newFixedThreadPool(8);
        var ready = new java.util.concurrent.CyclicBarrier(8);
        try
        {
            java.util.concurrent.Callable<Boolean> attempt = () -> {
                ready.await(4, java.util.concurrent.TimeUnit.SECONDS);
                var notice = service.escalate(43L, due);
                if (notice == null) return false;
                assertEquals(1L, notice.getUserId());
                assertEquals(43L, notice.getAlertId());
                assertEquals(4, notice.getNotifyType());
                return true;
            };
            int winners = 0;
            for (var result : pool.invokeAll(java.util.Collections.nCopies(8, attempt)))
                if (result.get()) winners++;
            assertEquals(1, winners);
        }
        finally
        {
            pool.shutdownNow();
        }
        assertTrue(mapper.due(due).isEmpty());
        assertEquals(1, delivery.pending(1L).size());
        assertEquals(4, delivery.pending(1L).get(0).getNotifyType());
        assertEquals(1, delivery.pending(7L).get(0).getNotifyType());
        assertEquals(2, db.queryForObject("select count(*) from alert_recipient where alert_id=43", Integer.class));
        publish(AlertChange.CLAIMED);
        assertTrue(delivery.pending(1L).isEmpty());
    }

    @Test
    void escalationRespectsDisabledOrMissingAdministratorClaimAndTransactionRollback()
    {
        publish(AlertChange.CREATED);
        var due = created.plusMinutes(10);
        db.update("update sys_user set status='1' where user_id=1");
        assertTrue(mapper.due(due).isEmpty());
        assertNull(service.escalate(43L, due));
        db.update("update sys_user set status='0' where user_id=1");
        new TransactionTemplate(transactions).executeWithoutResult(tx -> {
            assertNotNull(service.escalate(43L, due));
            tx.setRollbackOnly();
        });
        assertEquals(List.of(43L), mapper.due(due));
        db.update("update alert_data set status=2 where id=43");
        assertNull(service.escalate(43L, due));
        db.update("update alert_data set status=0 where id=43");
        db.update("delete from alert_recipient where user_id=1");
        assertNull(service.escalate(43L, due));
        assertTrue(mapper.due(due).isEmpty());
        assertEquals(0, db.queryForObject("select count(*) from alert_delivery where notify_type=4", Integer.class));
    }

    @Test
    void dailyStatsUseOnlyTheRecipientsOwnAlertsAndExcludeMissingHistory()
    {
        publish(AlertChange.CREATED);
        db.update("insert into alert_data (id,status,type,create_time,processing_time) "
            + "values (45,1,0,?,?), (46,0,0,?,null)", created, created.plusMinutes(8), created);
        db.update("insert into alert_recipient values (45,7),(46,8)");
        var start = created.toLocalDate().atStartOfDay();
        var before = mapper.daily(7L, start, created.plusMinutes(9)).get(0);
        assertEquals(2, before.getTotal());
        assertEquals(0, before.getTimedCount());
        assertEquals(0, before.getResponseCount());
        assertEquals(1, before.getCompletedCount());
        assertEquals(480L, before.getCompletionSeconds());
        var due = mapper.daily(7L, start, created.plusMinutes(10)).get(0);
        assertEquals(1, due.getTimedCount());
        assertEquals(1, due.getOverdueCount());
        assertEquals(1, due.getWaitingCount());
        db.update("update alert_data set status=1, claimed_at=?, processing_time=? where id=43",
            created.plusMinutes(11), created.plusMinutes(14));
        var day = mapper.daily(7L, start, created.plusMinutes(14)).get(0);
        assertEquals("2026-01-01", day.getStatDate());
        assertEquals(660L, day.getResponseSeconds());
        assertEquals(180L, day.getHandlingSeconds());
        assertEquals(1320L, day.getCompletionSeconds());
        assertEquals(1, day.getHandlingCount());
        assertEquals(1, day.getOverdueCount());
        assertEquals(0, day.getWaitingCount());
        assertEquals(0, mapper.daily(8L, start, created.plusMinutes(14)).get(0).getCompletedCount());
        assertTrue(mapper.daily(90L, start, created.plusMinutes(14)).isEmpty());
        assertThrows(com.zzyl.common.exception.ServiceException.class, () -> service.summary(7L, 500));
    }
}
