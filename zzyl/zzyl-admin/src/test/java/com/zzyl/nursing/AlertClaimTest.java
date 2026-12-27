package com.zzyl.nursing;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.pagehelper.PageHelper;
import com.zzyl.common.core.domain.entity.SysUser;
import com.zzyl.common.core.domain.model.LoginUser;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.framework.web.service.PermissionService;
import com.zzyl.nursing.iot.AlertController;
import com.zzyl.nursing.iot.AlertDeliveryController;
import com.zzyl.nursing.iot.AlertDeliveryService;
import com.zzyl.nursing.iot.AlertResponseController;
import com.zzyl.nursing.iot.AlertResponseService;
import com.zzyl.nursing.iot.AlertService;
import com.zzyl.nursing.iot.IotExceptionHandler;
import com.zzyl.nursing.iot.mapper.AlertMapper;
import com.zzyl.nursing.iot.mapper.AlertRuleMapper;
import com.zzyl.nursing.iot.mapper.SmartBedMapper;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Set;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 实际方法授权、事务及映射。每个接单线程独立获取内存库连接。 */
@SpringJUnitWebConfig(AlertClaimTest.Config.class)
class AlertClaimTest
{
    @TestConfiguration
    @EnableMethodSecurity
    @EnableTransactionManagement
    @Import({ PermissionService.class, AlertController.class, AlertService.class, AlertResponseController.class,
              AlertDeliveryController.class })
    @MockBean(AlertRuleMapper.class)
    static class Config
    {
        @Bean
        DataSource dataSource()
        {
            var source = new DriverManagerDataSource("jdbc:h2:mem:alertClaim;MODE=MySQL;DB_CLOSE_DELAY=-1");
            var db = new JdbcTemplate(source);
            AlertTestAccounts.create(db);
            db.update("insert into sys_user(user_id,nick_name) values(11,'合成甲'),(12,'合成乙'),(13,'合成丙'),(14,'合成丁')");
            db.update("insert into sys_user_role values (10,2),(11,2),(12,2),(13,2),(14,2)");
            return source;
        }

        @Bean
        DataSourceTransactionManager transactions(DataSource source)
        {
            return new DataSourceTransactionManager(source);
        }

        @Bean
        SqlSessionTemplate sql(DataSource source) throws Exception
        {
            var factory = new SqlSessionFactoryBean();
            factory.setDataSource(source);
            factory.setMapperLocations(new ClassPathResource("mapper/nursing/AlertMapper.xml"),
                new ClassPathResource("mapper/nursing/SmartBedMapper.xml"));
            return new SqlSessionTemplate(factory.getObject());
        }

        @Bean
        AlertMapper alerts(SqlSessionTemplate sql)
        {
            return sql.getMapper(AlertMapper.class);
        }
    }

    private static final String LIST = "nursing:alertData:list", HANDLE = "nursing:alertData:handle";
    private static final String CLAIM = "/alert-data/claim/43", COMPLETE = "/alert-data/handleAlertData/43";
    private static final String RESULT = "{\"processingResult\":\"已核实\"}";
    private static final String NO_PERMISSION = "你没有执行该操作的权限，请联系管理员授权。";
    private static final String NOT_RECEIVED = "你没有处理这条报警的权限，请返回自己的报警列表。";
    private static final String CLAIM_CONFLICT = "该报警已接单或已完成，请刷新列表查看。";
    private static final String OTHER_OWNER = "该报警已由其他员工接单，请返回列表查看进度。";
    private static final String COMPLETED = "报警已完成，请刷新列表查看结果。";
    @Autowired private AlertController controller;
    @Autowired private AlertResponseController responseController;
    @MockBean private AlertResponseService response;
    @Autowired private AlertDeliveryController deliveryController;
    @MockBean private AlertDeliveryService delivery;
    @Autowired private AlertService service;
    @Autowired private DataSourceTransactionManager transactions;
    @Autowired private SqlSessionTemplate sql;
    private JdbcTemplate db;
    private MockMvc mvc;

    @BeforeEach
    void setup()
    {
        mvc = MockMvcBuilders.standaloneSetup(controller, responseController, deliveryController)
            .setControllerAdvice(new IotExceptionHandler())
            .defaultRequest(get("/").accept("application/json")).build();
        db = new JdbcTemplate(transactions.getDataSource());
        db.execute("create table if not exists alert_data(id bigint primary key, status int, claimed_by bigint, "
            + "owner_id bigint, handover_to bigint, duty_version bigint default 0, follow_due_at timestamp, followed_at timestamp, "
            + "claimed_at timestamp, processor_id bigint, processor_name varchar, processing_time timestamp, "
            + "processing_result varchar, device_id bigint, binding_version int, iot_id varchar, device_name varchar, "
            + "product_key varchar, product_name varchar, function_id varchar, access_location varchar, location_type int, "
            + "physical_location_type int, device_description varchar, data_value varchar, alarm_time timestamp, "
            + "alert_rule_id bigint, alert_rule_name varchar, function_name varchar, alert_reason varchar, type int, "
            + "report_check_in_id bigint, elder_id bigint, create_time timestamp)");
        db.execute("create table if not exists alert_recipient(alert_id bigint, user_id bigint, primary key(alert_id,user_id))");
        db.update("insert into alert_data(id,status,alert_rule_id,type,device_id,binding_version) "
            + "values(43,0,9,0,1,1),(42,0,0,1,2,1),(41,1,9,0,3,1)");
        db.update("insert into alert_recipient values (43,7),(43,8),(42,7),(41,7)");
        login(7, LIST, HANDLE);
    }

    @AfterEach
    void clear()
    {
        SecurityContextHolder.clearContext();
        PageHelper.clearPage();
        db.update("delete from alert_recipient");
        db.update("delete from alert_data");
    }

    private void login(long id, String... permissions)
    {
        SysUser user = new SysUser(id);
        user.setUserName("员工" + id);
        LoginUser login = new LoginUser(id, 1L, user, Set.of(permissions));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(login, null));
    }

    private ResultActions write(String path, String body, int code) throws Exception
    {
        return mvc.perform(put(path).contentType("application/json").content(body))
            .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(code));
    }

    private void reject(String path, String body, int code, String message) throws Exception
    {
        String snapshot = "select * from alert_data order by id";
        var before = db.queryForList(snapshot);
        var failure = write(path, body, code).andExpect(jsonPath("$.msg").value(message))
            .andReturn().getResolvedException();
        assertNotNull(failure);
        Class<?> expected = NO_PERMISSION.equals(message) ? AccessDeniedException.class : ServiceException.class;
        assertEquals(expected, failure.getClass());
        assertEquals(before, db.queryForList(snapshot));
    }

    @Test
    void manualRetryRequiresSeparatePermissionAndUsesLoggedInIdentity() throws Exception
    {
        String retry = "nursing:alertData:retry";
        for (String permission : new String[]{ LIST, retry })
        {
            login(7, permission);
            mvc.perform(get("/alert-data/notices/failed")).andExpect(jsonPath("$.code").value(403));
            write("/alert-data/notices/25/retry", "", 403);
        }
        org.mockito.Mockito.verifyNoInteractions(delivery);
        login(7, LIST, retry);
        mvc.perform(get("/alert-data/notices/failed").param("user", "9")).andExpect(jsonPath("$.code").value(200));
        org.mockito.Mockito.verify(delivery).failed(7L);
        write("/alert-data/notices/25/retry", "{\"user\":9}", 200);
        org.mockito.Mockito.verify(delivery).retry(7L, 25L);
    }

    @Test
    void onlyTheAuthenticatedInboxCanAcknowledgeValidNoticeIds() throws Exception
    {
        String path = "/alert-data/notices/ack";
        login(8, HANDLE);
        write(path, "{\"ids\":[1]}", 403);
        mvc.perform(get("/alert-data/notices")).andExpect(jsonPath("$.code").value(403));
        login(7, LIST);
        write(path, "{\"ids\":[-1]}", 500);
        write(path, "{\"ids\":[]}", 500);
        org.mockito.Mockito.verifyNoInteractions(delivery);
        write(path, "{\"user\":8,\"ids\":[1,2]}", 200);
        org.mockito.Mockito.verify(delivery).acknowledge(7L, java.util.List.of(1L, 2L));
    }

    @Test
    void responseStatsRequireListPermissionAndIgnoreClientIdentity() throws Exception
    {
        login(8, HANDLE);
        mvc.perform(get("/alert-data/response")).andExpect(jsonPath("$.code").value(403));
        org.mockito.Mockito.verifyNoInteractions(response);
        login(7, LIST);
        mvc.perform(get("/alert-data/response").param("user", "8").param("days", "30"))
            .andExpect(jsonPath("$.code").value(200));
        org.mockito.Mockito.verify(response).summary(7L, 30);
    }

    @Test
    void bothActionsRequireInboxAndHandlePermissionsAndOriginalRecipient() throws Exception
    {
        for (String permission : new String[]{ LIST, HANDLE })
        {
            login(7, permission);
            reject(CLAIM, "", 403, NO_PERMISSION);
            reject(COMPLETE, RESULT, 403, NO_PERMISSION);
        }
        login(9, LIST, HANDLE);
        reject(CLAIM, "", 403, NOT_RECEIVED);
        reject(COMPLETE, RESULT, 403, NOT_RECEIVED);
        assertEquals(0, db.queryForObject("select status from alert_data where id=43", Integer.class));
    }

    @Test
    void onlyClaimantCanCompleteAndLateRequestsCannotOverwriteHistory() throws Exception
    {
        reject(COMPLETE, RESULT, 500, "请先确认接单，再填写处理结果。");
        write(CLAIM, "{\"claimedBy\":8,\"claimedAt\":\"2000-01-01\"}", 200);
        var claim = db.queryForMap("select status,claimed_by,claimed_at,processing_time from alert_data where id=43");
        assertEquals(2, claim.get("status"));
        assertEquals(7L, claim.get("claimed_by"));
        assertNotNull(claim.get("claimed_at"));
        assertNull(claim.get("processing_time"));
        mvc.perform(get("/alert-data/pageQuery").param("status", "2"))
            .andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.rows[0].claimedByMe").value(true))
            .andExpect(jsonPath("$.rows[0].claimedAt").exists()).andExpect(jsonPath("$.rows[0].claimedBy").doesNotExist());
        reject(CLAIM, "", 500, CLAIM_CONFLICT);
        login(8, LIST, HANDLE);
        mvc.perform(get("/alert-data/pageQuery").param("id", "43"))
            .andExpect(jsonPath("$.rows[0].claimedByMe").value(false));
        reject(CLAIM, "", 500, CLAIM_CONFLICT);
        reject(COMPLETE, RESULT, 403, OTHER_OWNER);
        login(7, LIST, HANDLE);
        write(COMPLETE, RESULT, 200);
        reject(COMPLETE, "{\"processingResult\":\"重复\"}", 500, COMPLETED);
        reject(CLAIM, "", 500, COMPLETED);
        var done = db.queryForMap("select * from alert_data where id=43");
        assertEquals(1, done.get("status"));
        assertEquals(7L, done.get("processor_id"));
        assertEquals("已核实", done.get("processing_result"));
        assertEquals(claim.get("claimed_at"), done.get("claimed_at"));
        assertNotNull(done.get("processing_time"));
        reject("/alert-data/claim/41", "", 500, COMPLETED);
        reject("/alert-data/handleAlertData/41", RESULT, 500, COMPLETED);
        assertNull(db.queryForObject("select claimed_at from alert_data where id=41", Object.class));
    }

    @Test
    void mapperRechecksRecipientAndOwnershipAtWriteTime()
    {
        var alerts = sql.getMapper(AlertMapper.class);
        assertEquals(0, alerts.claim(43L, 9L));
        assertEquals(0, alerts.resolve(43L, 7L, "员工7", "未接单"));
        assertEquals(1, alerts.claim(43L, 7L));
        assertEquals(0, alerts.resolve(43L, 8L, "员工8", "其他接收人"));
        db.update("delete from alert_recipient where alert_id=43 and user_id=7");
        assertEquals(0, alerts.resolve(43L, 7L, "员工7", "已失去接收权限"));
        assertEquals(2, db.queryForObject("select status from alert_data where id=43", Integer.class));
    }

    @Test
    void concurrentRecipientsHaveExactlyOneWinner() throws Exception
    {
        for (long id = 9; id <= 14; id++) db.update("insert into alert_recipient values (43,?)", id);
        var pool = Executors.newFixedThreadPool(8);
        var start = new CyclicBarrier(8);
        var started = db.queryForObject("select now()", Timestamp.class);
        long winner = 0;
        try
        {
            var attempts = new ArrayList<Future<Long>>();
            for (long id = 7; id <= 14; id++)
            {
                long user = id;
                attempts.add(pool.submit(() -> compete(start, user)));
            }
            for (var attempt : attempts)
            {
                long claimed = attempt.get(10, TimeUnit.SECONDS);
                if (claimed == 0) continue;
                assertEquals(0, winner, "同一报警只能有一位接单人");
                winner = claimed;
            }
            assertTrue(winner >= 7 && winner <= 14);
        }
        finally
        {
            pool.shutdownNow();
        }

        // 两个事务已经提交或回滚，主线程用独立连接读取最终归属。
        var finished = db.queryForObject("select now()", Timestamp.class);
        var claim = db.queryForMap("select * from alert_data where id=43");
        assertEquals(2, claim.get("status"));
        assertEquals(winner, claim.get("claimed_by"));
        var claimedAt = (Timestamp) claim.get("claimed_at");
        assertNotNull(claimedAt);
        assertFalse(claimedAt.before(started) || claimedAt.after(finished));
        assertNull(claim.get("processor_id"));
        assertNull(claim.get("processor_name"));
        assertNull(claim.get("processing_time"));
        assertNull(claim.get("processing_result"));

        long loser = winner == 7 ? 8 : 7;
        login(loser, LIST, HANDLE);
        reject(CLAIM, "", 500, CLAIM_CONFLICT);
        reject(COMPLETE, RESULT, 403, OTHER_OWNER);
        login(winner, LIST, HANDLE);
        reject(CLAIM, "", 500, CLAIM_CONFLICT);
        write(COMPLETE, RESULT, 200);
        var done = db.queryForMap("select * from alert_data where id=43");
        assertEquals(1, done.get("status"));
        assertEquals(winner, done.get("claimed_by"));
        assertEquals(claimedAt, done.get("claimed_at"));
        assertEquals(winner, done.get("processor_id"));
        assertEquals("员工" + winner, done.get("processor_name"));
        assertEquals("已核实", done.get("processing_result"));
        var completedAt = (Timestamp) done.get("processing_time");
        assertNotNull(completedAt);
        assertFalse(completedAt.before(claimedAt));
        login(loser, LIST, HANDLE);
        reject(CLAIM, "", 500, COMPLETED);
        reject(COMPLETE, RESULT, 500, COMPLETED);
    }

    private long compete(CyclicBarrier start, long user)
    {
        try
        {
            new TransactionTemplate(transactions).executeWithoutResult(tx -> {
                assertTrue(tx.isNewTransaction());
                assertDoesNotThrow(() -> start.await(5, TimeUnit.SECONDS));
                service.claim(43L, user);
            });
            return user;
        }
        catch (ServiceException conflict)
        {
            assertEquals(CLAIM_CONFLICT, conflict.getMessage());
            assertNull(conflict.getCode());
            return 0;
        }
    }

    @Test
    void twoTabsCannotOverwriteEachOthersCompletion() throws Exception
    {
        service.claim(43L, 7L);
        var pool = Executors.newFixedThreadPool(2);
        var start = new CyclicBarrier(2);
        try
        {
            var attempts = new ArrayList<Future<String>>();
            for (String result : new String[]{"已核实一", "已核实二"})
            {
                attempts.add(pool.submit(() -> {
                    start.await(5, TimeUnit.SECONDS);
                    try
                    {
                        service.resolve(43L, 7L, "员工7", result);
                        return result;
                    }
                    catch (ServiceException conflict)
                    {
                        assertTrue(Set.of(COMPLETED, "报警状态已变化，请刷新列表查看。").contains(conflict.getMessage()));
                        return null;
                    }
                }));
            }
            String a = attempts.get(0).get(10, TimeUnit.SECONDS);
            String b = attempts.get(1).get(10, TimeUnit.SECONDS);
            assertNotEquals(a == null, b == null);
            assertEquals(a == null ? b : a, db.queryForObject(
                "select processing_result from alert_data where id=43 and status=1 and processor_id=7", String.class));
        }
        finally
        {
            pool.shutdownNow();
        }
    }

    @Test
    void deviceAlertRollsBackAndRemainsHighlightedUntilCompletion()
    {
        db.execute("create table device(id bigint, binding_version int, managed int default 1, device_name varchar, iot_id varchar, "
            + "product_key varchar, product_name varchar, location_type int, physical_location_type int, "
            + "binding_location bigint, bound_floor bigint, bound_bed bigint, bound_elder bigint)");
        db.execute("create table check_in(id bigint, status int, bed_id bigint, elder_id bigint, "
            + "start_date timestamp, create_time timestamp, end_date timestamp)");
        db.execute("create table elder(id bigint, status int, bed_id bigint)");
        db.execute("create table bed(id bigint, bed_status int)");
        db.update("insert into device(id,binding_version,bound_floor,bound_bed) values(2,1,1,3)");
        db.update("insert into bed values(3,1)");
        db.update("insert into elder values(4,1,3)");
        db.update("insert into check_in values(5,0,3,4,current_date,current_date,dateadd('DAY',1,current_date))");
        db.update("update alert_data set report_check_in_id=5, alarm_time=now() where id=42");
        var beds = sql.getMapper(SmartBedMapper.class);
        new TransactionTemplate(transactions).executeWithoutResult(tx -> {
            service.claim(42L, 7L);
            tx.setRollbackOnly();
        });
        assertEquals(0, db.queryForObject("select status from alert_data where id=42", Integer.class));
        assertTrue(beds.floorSensors().get(0).isAlerting());
        service.claim(42L, 7L);
        assertTrue(beds.floorSensors().get(0).isAlerting());
        service.resolve(42L, 7L, "员工7", "已检查");
        assertFalse(beds.floorSensors().get(0).isAlerting());

        // 报警完成后样例仍需标明，避免将历史记录误看成实时数据。
        ObjectMapper json = new ObjectMapper();
        db.update("update device set product_key='qx-demo-band', iot_id='qx.demo.v1.band9', managed=0");
        var sample = json.valueToTree(beds.floorSensors().get(0));
        assertTrue(sample.path("offlineSample").asBoolean());
        assertFalse(sample.has("managed"));
        db.update("update device set managed=1");
        assertFalse(json.valueToTree(beds.floorSensors().get(0)).path("offlineSample").asBoolean());
    }
}
