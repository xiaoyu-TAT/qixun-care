package com.zzyl.nursing.archive;

import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInterceptor;
import com.zzyl.common.core.domain.entity.SysUser;
import com.zzyl.common.core.domain.model.LoginUser;
import com.zzyl.framework.web.service.PermissionService;
import com.zzyl.nursing.insights.metrics.HealthMetrics;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import javax.sql.DataSource;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringJUnitWebConfig(ResidentArchiveTest.Config.class)
class ResidentArchiveTest
{
    private static final String ARCHIVE = "nursing:archive:list";
    private static final String LIST = "nursing:checkIn:list";
    private static final String QUERY = "nursing:checkIn:query";
    private static final String CARE = "nursing:care:list";
    private static final String ROOT = "/nursing/archive/";
    private static final String CURRENT = ROOT + "111/";
    private static final String PREVIOUS = ROOT + "101/";

    @TestConfiguration
    @EnableWebMvc
    @EnableMethodSecurity
    @EnableTransactionManagement
    @ComponentScan("com.zzyl.nursing.archive")
    @MapperScan({"com.zzyl.nursing.archive.mapper", "com.zzyl.nursing.insights.metrics.mapper"})
    @Import({PermissionService.class, HealthMetrics.class})
    static class Config
    {
        @Bean
        DataSource source()
        {
            return new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        }

        @Bean
        DataSourceTransactionManager transactions(DataSource source)
        {
            return new DataSourceTransactionManager(source);
        }

        @Bean
        SqlSessionFactory sqlSessionFactory(DataSource source) throws Exception
        {
            var factory = new SqlSessionFactoryBean();
            factory.setDataSource(source);
            factory.setTypeAliasesPackage("com.zzyl.nursing.domain");
            factory.setMapperLocations(new ClassPathResource("mapper/nursing/CheckInMapper.xml"),
                new ClassPathResource("mapper/nursing/CareTaskMapper.xml"),
                new ClassPathResource("mapper/nursing/BookingOrderMapper.xml"),
                new ClassPathResource("mapper/nursing/InsightMetricsMapper.xml"),
                new ClassPathResource("mapper/nursing/ArchiveMapper.xml"));
            var paging = new PageInterceptor();
            var properties = new Properties();
            properties.setProperty("helperDialect", "mysql");
            paging.setProperties(properties);
            factory.setPlugins(paging);
            return factory.getObject();
        }
    }

    private MockMvc mvc;
    private JdbcTemplate db;

    @BeforeEach
    void setup(@Autowired WebApplicationContext context, @Autowired DataSource source)
    {
        mvc = MockMvcBuilders.webAppContextSetup(context).defaultRequest(get("/").accept("application/json")).build();
        db = new JdbcTemplate(source);
        db.execute("drop all objects");
        db.execute("create table check_in(id bigint, elder_id bigint, elder_name varchar, id_card_no varchar, "
            + "bed_id bigint, bed_number varchar, nursing_level_name varchar, status int, "
            + "start_date timestamp, end_date timestamp, create_time timestamp)");
        db.update("insert into check_in values "
            + "(111,11,'合成甲','111111111111111111',1,'甲床','一级',0,'2020-01-01','2099-01-01','2020-01-01'),"
            + "(112,12,'合成甲','222222222222222222',2,'乙床','二级',0,'2021-01-01','2099-01-01','2021-01-01'),"
            + "(101,11,'合成旧名','111111111111111111',2,'旧床','三级',1,'2018-01-01','2019-01-01','2018-01-01')");
        contracts();
        db.execute("create table bed(id bigint, bed_status int)");
        db.update("insert into bed values (1,1),(2,1)");
        login("*:*:*");
    }

    private void login(String... permissions)
    {
        SysUser user = new SysUser(7L);
        user.setUserName("合成员工");
        var principal = new LoginUser(7L, 1L, user, Set.of(permissions));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(principal, null));
    }

    @AfterEach
    void clear()
    {
        SecurityContextHolder.clearContext();
        PageHelper.clearPage();
    }

    @Test
    void searchAndHistoryArePagedByStayAndNeverMergeNames() throws Exception
    {
        mvc.perform(post(ROOT + "search").contentType("application/json").content("{\"elderName\":\"合成甲\"}")
                .param("pageSize", "1").param("pageNum", "2"))
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.total").value(2)).andExpect(jsonPath("$.rows.length()").value(1))
            .andExpect(jsonPath("$.rows[0].checkInId").value("111"))
            .andExpect(jsonPath("$.rows[0].startDate").value("2020-01-01 00:00:00"))
            .andExpect(jsonPath("$.rows[0].cardTail").value("1111"))
            .andExpect(content().string(not(containsString("111111111111111111"))));
        mvc.perform(get(CURRENT + "stays").param("elderId", "12"))
            .andExpect(jsonPath("$.total").value(2))
            .andExpect(jsonPath("$.rows[0].checkInId").value("111"))
            .andExpect(jsonPath("$.rows[1].checkInId").value("101"))
            .andExpect(jsonPath("$.rows[1].bedNumber").value("旧床"));
        mvc.perform(post(ROOT + "search").contentType("application/json").content("{\"elderName\":\"%\"}"))
            .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void menuDoesNotGrantAnyUnderlyingCapability() throws Exception
    {
        login(ARCHIVE);
        mvc.perform(post(ROOT + "search").contentType("application/json").content("{}"))
            .andExpect(jsonPath("$.code").value(403));
        login(LIST, QUERY);
        mvc.perform(get(CURRENT + "profile")).andExpect(jsonPath("$.code").value(403));

        login(ARCHIVE, LIST);
        mvc.perform(post(ROOT + "search").contentType("application/json").content("{}"))
            .andExpect(jsonPath("$.total").value(2));
        for (String section : new String[]{"profile", "contract", "changes", "stays", "care", "transfers", "watch",
                                           "alerts", "personalAlerts", "assessments", "orders"})
            mvc.perform(get(CURRENT + section)).andExpect(jsonPath("$.code").value(403));

        login(ARCHIVE, LIST, CARE, "nursing:care:manage");
        mvc.perform(get(CURRENT + "watch")).andExpect(jsonPath("$.code").value(403));
        mvc.perform(get(PREVIOUS + "care")).andExpect(jsonPath("$.code").value(403));
        login(ARCHIVE, LIST, "nursing:insights:list");
        mvc.perform(get(CURRENT + "watch")).andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void directoryAndEveryBusinessSectionRequireEffectiveStayWithoutHistoryPermission() throws Exception
    {
        login(ARCHIVE, LIST, CARE, "nursing:care:manage", "nursing:alertData:list", "nursing:healthAssessment:list",
            "nursing:order:list", "nursing:insights:list");
        db.update("update contract set start_date='2098-01-01',status=0 where check_in_id=111");
        mvc.perform(post(ROOT + "search").contentType("application/json").content("{}"))
            .andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.rows[0].checkInId").value("112"))
            .andExpect(jsonPath("$.rows[0].stayState").value("ACTIVE"));
        mvc.perform(post(ROOT + "search").contentType("application/json").content("{\"scope\":\"RESERVED\"}"))
            .andExpect(jsonPath("$.code").value(403));
        for (String section : new String[]{"care", "transfers", "watch", "alerts", "personalAlerts", "assessments", "orders"})
            mvc.perform(get(CURRENT + section).param("scope", "ACTIVE")).andExpect(jsonPath("$.code").value(403));
        db.update("update contract set start_date='2020-01-01',end_date='2021-01-01',status=1 where check_in_id=111");
        mvc.perform(get(CURRENT + "care")).andExpect(jsonPath("$.code").value(403));
        db.update("update contract set end_date='2099-01-01',status=3 where check_in_id=111");
        mvc.perform(get(CURRENT + "alerts")).andExpect(jsonPath("$.code").value(403));
        db.update("update bed set bed_status=0 where id=2");
        mvc.perform(post(ROOT + "search").contentType("application/json").content("{\"scope\":\"ACTIVE\"}"))
            .andExpect(jsonPath("$.total").value(0)).andExpect(jsonPath("$.rows").isEmpty());
        mvc.perform(get(ROOT + "112/assessments")).andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void historyUsesEffectiveStateAndAppliesSelectedScopeBeforePagination() throws Exception
    {
        login(ARCHIVE, LIST, QUERY);
        db.update("update contract set start_date='2098-01-01',status=0 where check_in_id=111");
        mvc.perform(post(ROOT + "search").contentType("application/json").content("{}"))
            .andExpect(jsonPath("$.total").value(3)).andExpect(jsonPath("$.rows[0].stayState").value("ACTIVE"))
            .andExpect(jsonPath("$.rows[1].stayState").value("RESERVED"))
            .andExpect(jsonPath("$.rows[2].stayState").value("CLOSED"));
        mvc.perform(get(CURRENT + "stays").param("scope", "CLOSED").param("pageSize", "1"))
            .andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.rows[0].checkInId").value("101"))
            .andExpect(jsonPath("$.rows[0].stayState").value("CLOSED"));
        mvc.perform(get(CURRENT + "stays").param("scope", "ACTIVE"))
            .andExpect(jsonPath("$.total").value(0)).andExpect(jsonPath("$.rows").isEmpty());
        assertState("RESERVED");
        db.update("update contract set start_date='2020-01-01' where check_in_id=111");
        assertState("ACTIVE");
        db.update("update check_in set create_time='2098-01-01' where id=111");
        assertState("RESERVED");
        db.update("update check_in set create_time='2020-01-01',end_date='2022-01-01' where id=111");
        assertState("EXPIRED");
        db.update("update check_in set end_date='2099-01-01' where id=111");
        db.update("update contract set end_date='2023-01-01',status=1 where check_in_id=111");
        assertState("EXPIRED");
        db.update("update contract set status=3 where check_in_id=111");
        assertState("TERMINATED");
        mvc.perform(post(ROOT + "search").contentType("application/json").content("{\"scope\":\"CLOSED\"}")
            .param("pageSize", "1")).andExpect(jsonPath("$.total").value(1))
            .andExpect(jsonPath("$.rows[0].checkInId").value("101"));
    }

    private void assertState(String expected) throws Exception
    {
        mvc.perform(get(CURRENT + "stays")).andExpect(jsonPath("$.rows[0].stayState").value(expected))
            .andExpect(jsonPath("$.rows[1].stayState").value("CLOSED"));
        mvc.perform(post(ROOT + "search").contentType("application/json")
                .content("{\"elderName\":\"合成甲\",\"scope\":\"" + expected + "\"}").param("pageSize", "1"))
            .andExpect(jsonPath("$.total").value("ACTIVE".equals(expected) ? 2 : 1))
            .andExpect(jsonPath("$.rows[0].stayState").value(expected));
    }

    @Test
    void inconsistentOrMissingAssociationsAreReviewOnlyAndMissingIdIsDistinct() throws Exception
    {
        for (String change : new String[]{"update contract set elder_id=12 where check_in_id=111",
            "update contract set elder_id=11 where check_in_id=111; update elder set bed_id=2 where id=11",
            "update elder set bed_id=1 where id=11; delete from bed where id=1",
            "insert into bed values(1,1); delete from elder where id=11"})
        {
            db.execute(change);
            login(ARCHIVE, LIST, QUERY);
            assertState("REVIEW");
            login(ARCHIVE, LIST, "nursing:alertData:list");
            mvc.perform(get(CURRENT + "alerts")).andExpect(jsonPath("$.code").value(403));
            mvc.perform(post(ROOT + "search").contentType("application/json").content("{}"))
                .andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.rows[0].checkInId").value("112"));
        }
        login(ARCHIVE, LIST, QUERY);
        for (String section : new String[]{"stays", "contract", "changes"})
            mvc.perform(get(ROOT + "9999/" + section)).andExpect(jsonPath("$.code").value(404));
    }

    @Test
    void invalidFiltersAndMissingDependenciesDoNotRevealDiagnostics() throws Exception
    {
        mvc.perform(post(ROOT + "search").contentType("application/json").content("{\"scope\":\"UNKNOWN\"}"))
            .andExpect(jsonPath("$.code").value(500));
        mvc.perform(get(CURRENT + "stays").param("scope", "UNKNOWN")).andExpect(jsonPath("$.code").value(500));
        for (String size : new String[]{"0", "101", "格式错误"})
            mvc.perform(get(CURRENT + "stays").param("pageSize", size)).andExpect(jsonPath("$.code").value(500))
                .andExpect(content().string(not(containsString("格式错误"))));
        mvc.perform(post(ROOT + "search").contentType("application/json")
                .content("{\"elderName\":\"" + "甲".repeat(51) + "\"}"))
            .andExpect(jsonPath("$.code").value(500));
        mvc.perform(get(CURRENT + "watch").param("days", "365")).andExpect(jsonPath("$.code").value(500));
        mvc.perform(get(CURRENT + "orders")).andExpect(jsonPath("$.code").value(500))
            .andExpect(content().string(not(containsString("care_order"))))
            .andExpect(jsonPath("$.msg").value(containsString("稍后重试")));
    }

    private void contracts()
    {
        db.execute("create table contract(id bigint, check_in_id bigint, elder_id bigint, contract_name varchar, "
            + "contract_number varchar, third_party_phone varchar, status int, sign_date timestamp, "
            + "start_date timestamp, end_date timestamp, agreement_path varchar)");
        db.update("insert into contract values "
            + "(1,111,11,'本次合同','新合同编号','00000000001',1,'2020-01-01','2020-01-01','2099-01-01','合成附件'),"
            + "(2,101,11,'前次合同','旧合同编号','00000000002',2,'2018-01-01','2018-01-01','2019-01-01','合成附件')");
        db.execute("create table elder(id bigint, status int, bed_id bigint)");
        db.update("insert into elder values(11,1,1),(12,1,2)");
        db.update("insert into contract(id,check_in_id,elder_id,status,start_date,end_date) "
            + "values (3,112,12,1,'2021-01-01','2099-01-01')");
    }

    @Test
    void historicalProfileAndContractUseOnlySelectedSnapshot() throws Exception
    {
        db.execute("create table check_in_config(check_in_id bigint, fee_start_date timestamp, fee_end_date timestamp, "
            + "deposit decimal, nursing_fee decimal, bed_fee decimal)");
        db.update("insert into check_in_config values (101,'2018-01-01','2019-01-01',100,200,300)");
        login(ARCHIVE, LIST, QUERY, "nursing:checkIn:sensitive");
        mvc.perform(get(PREVIOUS + "profile"))
            .andExpect(jsonPath("$.data.stayState").value("CLOSED"))
            .andExpect(jsonPath("$.data.bedNumber").value("旧床"))
            .andExpect(jsonPath("$.data.nursingLevelName").value("三级"))
            .andExpect(jsonPath("$.data.elderName").value("合成旧名"))
            .andExpect(content().string(not(containsString("111111111111111111"))));
        mvc.perform(get(PREVIOUS + "contract"))
            .andExpect(jsonPath("$.data.contractName").value("前次合同"))
            .andExpect(jsonPath("$.data.phoneTail").value("0002"))
            .andExpect(content().string(not(containsString("合成附件"))))
            .andExpect(content().string(not(containsString("00000000002"))));
        db.update("delete from contract where check_in_id=112");
        mvc.perform(get(ROOT + "112/contract")).andExpect(jsonPath("$.code").value(200))
            .andExpect(jsonPath("$.data").doesNotExist());
        mvc.perform(get(ROOT + "9999/profile")).andExpect(jsonPath("$.code").value(404));
    }

    @Test
    void changesArePagedWithinOneStayWithoutContractNumbersOperatorsOrFiles() throws Exception
    {
        db.execute("create table stay_change(check_in_id bigint, revision int, action_type varchar, changed_at timestamp, "
            + "old_bed_number varchar, new_bed_number varchar, old_contract_until timestamp, new_contract_until timestamp, "
            + "operator_name varchar, old_contract_number varchar, old_agreement_path varchar)");
        db.update("insert into stay_change values "
            + "(101,1,'RENEW','2018-02-01','原床',null,'2018-05-01','2019-01-01','内部人员','完整编号','内部路径'),"
            + "(101,2,'MOVE','2018-03-01','原床','旧床','2019-01-01',null,'内部人员','完整编号','内部路径'),"
            + "(101,3,'CHECKOUT','2018-04-01','旧床',null,'2019-01-01',null,'内部人员','完整编号','内部路径'),"
            + "(111,1,'MOVE','2021-01-01','其他床位','甲床',null,null,null,null,null)");
        login(ARCHIVE, LIST, QUERY);
        mvc.perform(get(PREVIOUS + "changes").param("pageSize", "2").param("checkInId", "111"))
            .andExpect(jsonPath("$.total").value(3)).andExpect(jsonPath("$.rows.length()").value(2))
            .andExpect(jsonPath("$.rows[0].actionType").value("CHECKOUT"))
            .andExpect(jsonPath("$.rows[0].changedAt").value("2018-04-01 00:00:00"))
            .andExpect(jsonPath("$.rows[0].oldBedNumber").value("旧床"))
            .andExpect(jsonPath("$.rows[1].actionType").value("MOVE"))
            .andExpect(jsonPath("$.rows[1].oldBedNumber").value("原床"))
            .andExpect(jsonPath("$.rows[1].newBedNumber").value("旧床"))
            .andExpect(jsonPath("$.rows[1].oldContractUntil").doesNotExist())
            .andExpect(content().string(not(containsString("其他床位"))))
            .andExpect(content().string(not(containsString("内部人员"))))
            .andExpect(content().string(not(containsString("完整编号"))))
            .andExpect(content().string(not(containsString("内部路径"))));
        mvc.perform(get(PREVIOUS + "changes").param("pageSize", "2").param("pageNum", "2"))
            .andExpect(jsonPath("$.rows[0].revision").value(1))
            .andExpect(jsonPath("$.rows[0].actionType").value("RENEW"))
            .andExpect(jsonPath("$.rows[0].oldBedNumber").doesNotExist())
            .andExpect(jsonPath("$.rows[0].oldContractUntil").value("2018-05-01 00:00:00"))
            .andExpect(jsonPath("$.rows[0].newContractUntil").value("2019-01-01 00:00:00"));
        mvc.perform(get(ROOT + "112/changes")).andExpect(jsonPath("$.total").value(0));
        mvc.perform(get(ROOT + "9999/changes")).andExpect(jsonPath("$.code").value(404));
    }

    @Test
    void alertsRequireReceiptEvenForManagersAndUnlinkedRecordsStaySeparate() throws Exception
    {
        db.execute("create table alert_data(id bigint, report_check_in_id bigint, elder_id bigint, type int, "
            + "alert_rule_name varchar, status int, create_time timestamp, claimed_at timestamp, processing_time timestamp, "
            + "processor_name varchar, processing_result varchar, claimed_by bigint, owner_id bigint, "
            + "handover_to bigint, follow_due_at timestamp)");
        db.execute("create table alert_recipient(alert_id bigint, user_id bigint)");
        db.update("insert into alert_recipient values (1,7),(2,8),(3,7),(4,7),(5,7),(6,7)");
        db.update("insert into alert_data(id, report_check_in_id, elder_id, type, status, processing_time, processing_result) "
            + "values (1,111,0,1,1,'2022-01-02','私密处置原文'), (2,111,0,1,0,null,null), (3,101,0,1,0,null,null), "
            + "(4,null,11,0,2,null,null), (5,null,12,0,0,null,null), (6,111,12,0,0,null,null)");
        db.update("update alert_data set claimed_by=7, claimed_at='2022-01-01', owner_id=8, "
            + "handover_to=7, follow_due_at='2022-01-02' where id=4");
        login(ARCHIVE, LIST, QUERY, "nursing:alertData:list");
        mvc.perform(get(CURRENT + "alerts").param("user", "8"))
            .andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.rows[0].id").value("1"))
            .andExpect(jsonPath("$.rows[0].processingTime").exists())
            .andExpect(content().string(not(containsString("私密处置原文"))));
        mvc.perform(get(CURRENT + "personalAlerts"))
            .andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.rows[0].id").value("4"))
            .andExpect(jsonPath("$.msg").value(containsString("未关联入住")))
            .andExpect(jsonPath("$.rows[0].claimedByMe").value(true))
            .andExpect(jsonPath("$.rows[0].ownedByMe").value(false))
            .andExpect(jsonPath("$.rows[0].awaitingMe").value(true))
            .andExpect(jsonPath("$.rows[0].handoverPending").value(true))
            .andExpect(jsonPath("$.rows[0].overdue").value(true))
            .andExpect(jsonPath("$.rows[0].ownerId").doesNotExist())
            .andExpect(jsonPath("$.rows[0].handoverTo").doesNotExist());
        db.update("update alert_data set owner_id=null, handover_to=null where id=4");
        mvc.perform(get(CURRENT + "personalAlerts")).andExpect(jsonPath("$.rows[0].ownedByMe").value(true))
            .andExpect(jsonPath("$.rows[0].handoverPending").value(false));
        db.update("update alert_data set status=1 where id=4");
        mvc.perform(get(CURRENT + "personalAlerts")).andExpect(jsonPath("$.rows[0].overdue").value(false));
        mvc.perform(get(PREVIOUS + "alerts")).andExpect(jsonPath("$.rows[0].id").value("3"));
    }

    @Test
    void assessmentsArePersonalOnlyAndNeverReturnReportOrDocument() throws Exception
    {
        login(ARCHIVE, LIST, "nursing:healthAssessment:list");
        db.execute("create table health_assessment(id bigint, id_card varchar, assessment_time timestamp, "
            + "health_score decimal, risk_level varchar, nursing_level_name varchar, report_summary varchar)");
        db.update("insert into health_assessment values (1,'111111111111111111','2017-01-01',80,'healthy','三级','私密报告'),"
            + "(2,'222222222222222222','2022-01-01',90,'healthy','二级','同名报告')");
        mvc.perform(get(CURRENT + "assessments"))
            .andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.rows[0].id").value("1"))
            .andExpect(jsonPath("$.msg").value(containsString("未关联入住")))
            .andExpect(content().string(not(containsString("111111111111111111"))))
            .andExpect(content().string(not(containsString("私密报告"))));
        // 两份旧数据即使掩码一致，也不能作为同一人的证据。
        db.update("update check_in set id_card_no='111***********1111' where id=111");
        db.update("update health_assessment set id_card='111***********1111'");
        mvc.perform(get(CURRENT + "assessments")).andExpect(jsonPath("$.total").value(0));
        db.update("update check_in set id_card_no='' where id=111");
        db.update("update health_assessment set id_card=''");
        mvc.perform(get(CURRENT + "assessments")).andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void ordersAndBillsCannotRestoreExpiredFamilyAccess() throws Exception
    {
        db.execute("create table family_member(id bigint, phone varchar)");
        db.execute("create table family_watch_link(id bigint, member_id bigint, check_in_id bigint)");
        db.execute("create table care_order(id bigint, elder_id bigint, check_in_id bigint, link_id bigint, member_id bigint, "
            + "project_name varchar, amount decimal(10,2), status int, service_time timestamp, completed_at timestamp)");
        db.execute("alter table care_order add column started_at timestamp");
        db.execute("alter table care_order add column aborted_at timestamp");
        db.execute("create table care_bill(id bigint, order_id bigint, amount decimal(10,2), confirmed_at timestamp)");
        db.update("insert into family_member values (5,'00000000001')");
        db.update("insert into family_watch_link values (8,5,111)");
        db.update("insert into care_order(id,elder_id,check_in_id,link_id,member_id,project_name,amount,status,service_time,completed_at) "
            + "values (1,11,111,8,5,'合成项目',12.30,1,'2022-01-01','2022-01-01'),"
            + "(2,11,101,8,5,'旧项目',20,1,'2018-01-01',null),(3,12,111,8,5,'错误关联',50,0,'2024-01-01',null)");
        db.update("insert into care_bill values (4,1,12.30,'2022-01-02'),(5,2,20,null)");
        login(ARCHIVE, LIST, QUERY, "nursing:order:list");
        mvc.perform(get(CURRENT + "orders")).andExpect(jsonPath("$.total").value(1))
            .andExpect(jsonPath("$.rows[0].billId").value("4"))
            .andExpect(jsonPath("$.rows[0].billAmount").value("12.30"))
            .andExpect(jsonPath("$.rows[0].confirmedAt").exists());
        mvc.perform(get(PREVIOUS + "orders")).andExpect(jsonPath("$.total").value(0));
        db.update("insert into care_order values "
            + "(4,11,111,8,5,'合成服务',9,3,'2023-01-01',null,'2023-01-01',null),"
            + "(5,11,111,8,5,'中止服务',8,4,'2024-01-01',null,'2024-01-01','2024-01-02')");
        // 旧数据若意外带账单，未完成订单也不能显示为待核对。
        db.update("insert into care_bill values (6,5,8,null)");
        mvc.perform(get(CURRENT + "orders")).andExpect(jsonPath("$.total").value(3))
            .andExpect(jsonPath("$.rows[0].status").value(4))
            .andExpect(jsonPath("$.rows[0].abortedAt").value("2024-01-02 00:00:00"))
            .andExpect(jsonPath("$.rows[0].billId").doesNotExist())
            .andExpect(jsonPath("$.rows[1].status").value(3))
            .andExpect(jsonPath("$.rows[1].startedAt").value("2023-01-01 00:00:00"))
            .andExpect(jsonPath("$.rows[1].billId").doesNotExist());
        db.update("delete from family_watch_link");
        mvc.perform(get(CURRENT + "orders")).andExpect(jsonPath("$.total").value(0));
    }

    private void staffing()
    {
        db.execute("create table sys_user(user_id bigint, nick_name varchar, status varchar, del_flag varchar)");
        db.execute("create table sys_role(role_id bigint, role_key varchar, status varchar, del_flag varchar)");
        db.execute("create table sys_user_role(user_id bigint, role_id bigint)");
        db.execute("create table sys_menu(menu_id bigint, perms varchar, status varchar)");
        db.execute("create table sys_role_menu(role_id bigint, menu_id bigint)");
        db.execute("create table care_duty(user_id bigint, check_in_id bigint, shift_no int)");
        db.execute("create table care_task(id bigint, check_in_id bigint, elder_id bigint, project_name varchar, "
            + "plan_name varchar, scheduled_at timestamp, executed_at timestamp, status int, assignee_id bigint, pending_to_id bigint)");
        db.update("insert into sys_user values (7,'员工甲','0','0'),(8,'员工乙','0','0')");
        db.update("insert into sys_role values (1,'iot_nurse','0','0')");
        db.update("insert into sys_user_role values (7,1)");
        db.update("insert into sys_menu values (1,'nursing:care:list','0'),(2,'nursing:care:execute','0')");
        db.update("insert into sys_role_menu values (1,1),(1,2)");
        db.update("insert into care_task(id,check_in_id,elder_id,status,assignee_id,pending_to_id) values "
            + "(1,111,11,0,8,7),(2,111,11,0,8,null),(3,101,11,1,7,null),(4,111,12,0,7,null)");
    }

    @Test
    void handoversUseTheSameTaskScopeAndCannotBeExpandedByParameters() throws Exception
    {
        staffing();
        db.execute("create table care_transfer(id bigint, task_id bigint, kind int, from_user_id bigint, to_user_id bigint, "
            + "created_at timestamp, confirmed_at timestamp, cancelled_at timestamp)");
        db.update("insert into care_transfer(id,task_id,kind,from_user_id,to_user_id) values (10,1,1,8,7),(11,2,1,8,7)");
        login(ARCHIVE, LIST, CARE);
        mvc.perform(get(CURRENT + "care").param("manager","true").param("user","8"))
            .andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.rows[0].id").value("1"));
        mvc.perform(get(CURRENT + "transfers")).andExpect(jsonPath("$.total").value(1))
            .andExpect(jsonPath("$.rows[0].id").value("10"));
        db.update("update sys_user set status='1' where user_id=7");
        mvc.perform(get(CURRENT + "transfers")).andExpect(jsonPath("$.total").value(0));
        login(ARCHIVE, LIST, QUERY, CARE, "nursing:care:manage");
        mvc.perform(get(CURRENT + "care").param("pageSize","1"))
            .andExpect(jsonPath("$.total").value(2)).andExpect(jsonPath("$.rows.length()").value(1));
        mvc.perform(get(PREVIOUS + "care")).andExpect(jsonPath("$.rows[0].id").value("3"));
    }

    @Test
    void trendsUseCurrentAssignmentsAndKeepMissingSamplesDistinct() throws Exception
    {
        staffing();
        db.update("delete from care_task where id=4");
        db.execute("create table device(id bigint, bound_elder bigint, binding_version int, binding_time timestamp, product_name varchar)");
        db.execute("create table device_data(device_id bigint, binding_version int, binding_location bigint, "
            + "service_id varchar, function_id varchar, data_value varchar, alarm_time timestamp)");
        db.update("insert into device values(1,11,2,'2020-02-01','合成手表')");
        login(ARCHIVE, LIST, QUERY, CARE, "nursing:insights:list");
        mvc.perform(get(CURRENT + "watch").param("manager","true")).andExpect(jsonPath("$.code").value(403));
        db.update("update care_task set assignee_id=7 where id=1");
        mvc.perform(get(CURRENT + "watch")).andExpect(jsonPath("$.code").value(200))
            .andExpect(jsonPath("$.data.indicators[0].missingDays").value(7))
            .andExpect(jsonPath("$.data.indicators[0].average").isEmpty());
        mvc.perform(get(PREVIOUS + "watch")).andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void replayingMenuInsertPreservesExistingMenuAndHistory() throws Exception
    {
        db.execute("create table sys_menu(menu_id bigint auto_increment primary key, menu_name varchar, "
            + "parent_id bigint, order_num int, path varchar, component varchar, is_cache int, menu_type varchar, "
            + "perms varchar, icon varchar, create_by varchar, create_time timestamp)");
        db.update("insert into sys_menu(menu_name,parent_id,path,menu_type) values('入退管理',0,'enterQuit','M')");
        String script = Files.readString(Paths.get("../sql/41-resident-archive.sql"));
        // H2 只执行原始菜单语句，MySQL 的索引判断交由迁移回归。
        String insert = script.substring(script.indexOf("INSERT INTO sys_menu"));
        assertEquals(1, db.update(insert));
        db.update("update sys_menu set menu_name='原有名称' where path='archive'");
        assertEquals(0, db.update(insert));
        assertEquals("原有名称", db.queryForObject("select menu_name from sys_menu where perms='nursing:archive:list' "
            + "and component='nursing/archive/index' and is_cache=1 and parent_id=1", String.class));
        assertEquals(3, db.queryForObject("select count(*) from check_in", Integer.class));
    }
}
