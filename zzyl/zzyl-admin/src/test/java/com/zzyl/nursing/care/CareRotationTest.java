package com.zzyl.nursing.care;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zzyl.common.core.domain.entity.SysUser;
import com.zzyl.common.core.domain.model.LoginUser;
import com.zzyl.framework.config.MybatisPlusConfig;
import com.zzyl.framework.web.service.PermissionService;
import com.zzyl.nursing.care.mapper.CareRotationMapper;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringJUnitWebConfig(CareRotationTest.Config.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class CareRotationTest
{
    @TestConfiguration
    @EnableMethodSecurity
    @EnableTransactionManagement
    @Import({PermissionService.class, CareRotationController.class, CareRotationService.class})
    static class Config
    {
        @Bean CareFixture fixture() throws Exception
        {
            return new CareFixture();
        }

        @Bean PlatformTransactionManager transactions(CareFixture fixture)
        {
            return fixture.tx.getTransactionManager();
        }

        @Bean CareRotationMapper rotations(CareFixture fixture) throws Exception
        {
            var factory = new SqlSessionFactoryBean();
            factory.setDataSource(fixture.db.getDataSource());
            factory.setPlugins(new MybatisPlusConfig().mybatisPlusInterceptor());
            factory.setMapperLocations(new ClassPathResource("mapper/nursing/CareTaskMapper.xml"),
                new ClassPathResource("mapper/nursing/CareRotationMapper.xml"));
            return new SqlSessionTemplate(factory.getObject()).getMapper(CareRotationMapper.class);
        }
    }

    private static final String URL = "/nursing/care/rotation";
    private static final String LIST = "nursing:care:list", MANAGE = "nursing:care:manage";
    private static final String FIRST = row(0, 7, "7,7,7,7,7,8,8");
    private static final String SECOND = row(2, 8, "8,8,8,8,8,7,7");
    private static final ObjectMapper JSON = new ObjectMapper();

    @Autowired private CareRotationController controller;
    @Autowired private CareFixture fixture;
    private JdbcTemplate db;
    private MockMvc mvc;

    @BeforeEach
    void setup()
    {
        db = fixture.db;
        db.execute("create table if not exists care_rotation(shift_no tinyint not null, base_user_id bigint not null, "
            + "day_no tinyint not null, user_id bigint not null, operator_id bigint not null, "
            + "updated_at timestamp not null default current_timestamp, primary key(shift_no,base_user_id,day_no), "
            + "unique(day_no,user_id), check(day_no between 1 and 7 and shift_no between 0 and 2))");
        mvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new CareExceptionHandler())
            .defaultRequest(get("/").accept("application/json")).build();
        login(LIST, MANAGE);
    }

    private static void login(String... permissions)
    {
        var user = new SysUser(15L);
        user.setUserName("合成主管");
        var login = new LoginUser(15L, 1L, user, Set.of(permissions));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(login, null));
    }

    @AfterEach
    void clear()
    {
        SecurityContextHolder.clearContext();
    }

    private static String row(int shift, long base, String days)
    {
        return "{\"shiftNo\":" + shift + ",\"baseUserId\":" + base + ",\"days\":[" + days + "]}";
    }

    private static String form(String revision, String... rows)
    {
        return "{\"revision\":\"" + revision + "\",\"rows\":[" + String.join(",", rows) + "],\"operatorId\":999}";
    }

    private ResultActions write(String body) throws Exception
    {
        return mvc.perform(put(URL).contentType("application/json").content(body));
    }

    private static JsonNode json(ResultActions result) throws Exception
    {
        return JSON.readTree(result.andReturn().getResponse().getContentAsByteArray());
    }

    private String revision() throws Exception
    {
        return json(mvc.perform(get(URL)).andExpect(jsonPath("$.code").value(200)))
            .get("data").get("revision").textValue();
    }

    @Test
    void bothPermissionsAreRequiredForReadingAndWriting() throws Exception
    {
        String initial = revision();
        for (String permission : List.of(LIST, MANAGE, "nursing:care:execute"))
        {
            login(permission);
            mvc.perform(get(URL)).andExpect(jsonPath("$.code").value(403)).andExpect(jsonPath("$.data").doesNotExist());
            write(form(initial, FIRST)).andExpect(jsonPath("$.code").value(403));
        }
        login(LIST, "nursing:care:execute");
        mvc.perform(get(URL)).andExpect(jsonPath("$.code").value(403));
        write(form(initial, FIRST)).andExpect(jsonPath("$.code").value(403));
        assertEquals(0, db.queryForObject("select count(*) from care_rotation", Integer.class));
    }

    @Test
    void managerCanReplaceAndClearAWeekWithoutChangingFixedDutiesOrExistingTasks() throws Exception
    {
        fixture.mapper.saveDuty(100L, 0, 7L, 1L, CareFixture.NOW);
        fixture.transaction(() -> new CarePlanner(fixture.mapper, 60).generate(100L, CareFixture.NOW));
        var tasks = db.queryForList("select * from care_task order by id");
        var duties = db.queryForList("select * from care_duty");
        mvc.perform(get(URL)).andExpect(status().isOk()).andExpect(jsonPath("$.code").value(200))
            .andExpect(jsonPath("$.data.rows").isEmpty()).andExpect(jsonPath("$.data.revision").isNotEmpty())
            .andExpect(jsonPath("$.data.staff[*].id").value(contains(7, 8)))
            .andExpect(jsonPath("$.data.staff[*].name").value(contains("甲", "乙")));
        String initial = revision();
        write(form(initial, SECOND, FIRST)).andExpect(jsonPath("$.code").value(200));
        assertEquals(14, db.queryForObject("select count(*) from care_rotation where operator_id=15", Integer.class));
        mvc.perform(get(URL)).andExpect(jsonPath("$.data.rows[*].shiftNo").value(contains(0, 2)))
            .andExpect(jsonPath("$.data.rows[*].baseUserId").value(contains(7, 8)))
            .andExpect(jsonPath("$.data.rows[0].days").value(contains(7, 7, 7, 7, 7, 8, 8)))
            .andExpect(jsonPath("$.data.rows[1].days").value(contains(8, 8, 8, 8, 8, 7, 7)));
        String saved = revision();
        assertNotEquals(initial, saved);
        write(form(initial)).andExpect(jsonPath("$.msg").value("周排班已发生变化，请刷新后重新编辑。"));
        write(form(saved, FIRST)).andExpect(jsonPath("$.code").value(200));
        assertEquals(7, db.queryForObject("select count(*) from care_rotation", Integer.class));
        write(form(saved, SECOND)).andExpect(jsonPath("$.code").value(500));
        write(form(revision())).andExpect(jsonPath("$.code").value(200));
        mvc.perform(get(URL)).andExpect(jsonPath("$.data.rows").isEmpty());
        assertEquals(duties, db.queryForList("select * from care_duty"));
        assertEquals(tasks, db.queryForList("select * from care_task order by id"));
    }

    private void invalidInput(String body) throws Exception
    {
        write(body).andExpect(jsonPath("$.code").value(500))
            .andExpect(jsonPath("$.msg").value(org.hamcrest.Matchers.anyOf(
                startsWith("请"), startsWith("缺少"), startsWith("提交的信息"))));
    }

    @Test
    void rejectsIncompleteWeeksAndCoercedOrInvalidNumbersBeforeReplacingAnything() throws Exception
    {
        write(form(revision(), FIRST)).andExpect(jsonPath("$.code").value(200));
        String saved = revision();
        String prefix = "{\"revision\":\"" + saved + "\"";
        for (String bad : List.of("{\"rows\":[]}", form(" "), prefix + "}", prefix + ",\"rows\":null}",
                form(saved, "null"), form(saved, "{}"), form(saved, FIRST.replace("\"shiftNo\":0,", "")),
                form(saved, FIRST.replace("\"baseUserId\":7,", "")), form(saved, row(-1, 7, "7,7,7,7,7,7,7")),
                form(saved, row(3, 7, "7,7,7,7,7,7,7")), form(saved, row(1, 0, "7,7,7,7,7,7,7")),
                form(saved, FIRST.replace("\"shiftNo\":0", "\"shiftNo\":0.8")),
                form(saved, FIRST.replace("\"baseUserId\":7", "\"baseUserId\":\"7\""))))
            invalidInput(bad);
        for (String days : List.of("", "7,7,7,7,7,7", "7,7,7,7,7,7,7,7", "7,7,7,7,7,7,null",
                "7,7,7,7,7,7,0", "7,7,7,7,7,7,-1", "7,7,7,7,7,7,7.1", "7,7,7,7,7,7,\"7\""))
            invalidInput(form(saved, row(1, 7, days)));
        assertEquals(saved, revision());
    }

    @Test
    void rejectsRepeatedBasesAndSameDayAssignmentsEvenAcrossShifts() throws Exception
    {
        String initial = revision();
        for (int shift : List.of(0, 1, 2))
        {
            write(form(initial, FIRST, row(shift, 7, "8,8,8,8,8,7,7")))
                .andExpect(jsonPath("$.msg").value("同一负责人只能设置一个原岗，请移除重复的排班行。"));
            write(form(initial, FIRST, row(shift, 8, "8,8,8,8,8,7,8")))
                .andExpect(jsonPath("$.msg").value("同一护理员每天只能排一个岗位，请调整周日的排班。"));
        }
        assertEquals(initial, revision());
    }

    @Test
    void rechecksAccountRoleAndEffectivePermissionsForBothBaseAndRelief() throws Exception
    {
        String initial = revision();
        for (int invalid : List.of(9, 10, 99))
        {
            write(form(initial, row(1, invalid, "7,7,7,7,7,7,7")))
                .andExpect(jsonPath("$.msg").value(startsWith("原岗负责人或值班人员已不可用")));
            write(form(initial, row(1, 7, "7,7,7,7,7,7," + invalid)))
                .andExpect(jsonPath("$.msg").value(startsWith("原岗负责人或值班人员已不可用")));
        }
        db.update("update sys_role set del_flag=2 where role_id=1");
        mvc.perform(get(URL)).andExpect(jsonPath("$.data.staff").isEmpty());
        write(form(initial, FIRST)).andExpect(jsonPath("$.code").value(500));
        db.update("update sys_role set del_flag=0 where role_id=1");
        db.update("update sys_role_menu set role_id=2 where menu_id=2");
        db.update("insert into sys_user_role values(7,2),(8,2)");
        write(form(initial, FIRST)).andExpect(jsonPath("$.code").value(200));
        String saved = revision();
        db.update("update sys_role set status=1 where role_id=2");
        write(form(saved, SECOND)).andExpect(jsonPath("$.code").value(500));
        db.update("update sys_role set status=0 where role_id=2");
        db.update("update sys_menu set status=1 where menu_id=2");
        mvc.perform(get(URL)).andExpect(jsonPath("$.data.staff").isEmpty());
        write(form(saved, SECOND)).andExpect(jsonPath("$.code").value(500));
        db.update("update sys_menu set status=1 where menu_id=1");
        write(form(saved)).andExpect(jsonPath("$.msg").value("护理工作台未启用，请联系管理员检查菜单配置。"));
        assertEquals(saved, revision());
    }

    @Test
    void historicalIdsRemainVisibleAndCanBeCorrectedAfterStaffChanges() throws Exception
    {
        write(form(revision(), FIRST)).andExpect(jsonPath("$.code").value(200));
        String saved = revision();
        db.update("update sys_user set del_flag=2 where user_id=8");
        mvc.perform(get(URL)).andExpect(jsonPath("$.data.staff[*].id").value(contains(7)))
            .andExpect(jsonPath("$.data.rows[0].days").value(contains(7, 7, 7, 7, 7, 8, 8)));
        write(form(saved, FIRST)).andExpect(jsonPath("$.code").value(500));
        write(form(saved, row(0, 7, "7,7,7,7,7,7,7"))).andExpect(jsonPath("$.code").value(200));
        db.update("delete from sys_user where user_id=7");
        db.update("delete from care_rotation where day_no=2");
        mvc.perform(get(URL)).andExpect(jsonPath("$.data.staff").isEmpty())
            .andExpect(jsonPath("$.data.rows[0].baseUserId").value(7))
            .andExpect(jsonPath("$.data.rows[0].days.length()").value(7))
            .andExpect(jsonPath("$.data.rows[0].days[1]").isEmpty())
            .andExpect(jsonPath("$.data.rows[0].days[2]").value(7));
        write(form(revision())).andExpect(jsonPath("$.code").value(200));
        assertEquals(0, db.queryForObject("select count(*) from care_rotation", Integer.class));
    }

    @Test
    void failureAfterDeletingOldSlotsRollsBackTheEntireWeek() throws Exception
    {
        write(form(revision(), FIRST)).andExpect(jsonPath("$.code").value(200));
        String saved = revision();
        var before = db.queryForList("select * from care_rotation order by day_no");
        db.execute("alter table care_rotation add constraint reject_second check(base_user_id <> 8)");
        write(form(saved, FIRST, SECOND)).andExpect(jsonPath("$.code").value(500))
            .andExpect(jsonPath("$.msg").value("护理服务暂时不可用，请稍后重试。若问题持续，请联系管理员。"));
        assertEquals(before, db.queryForList("select * from care_rotation order by day_no"));
        assertEquals(saved, revision());
    }

    @Test
    void onlyOneManagerCanReplaceTheSameRevisionEvenWhenInitiallyEmpty() throws Exception
    {
        String initial = revision();
        // 两个请求的行键和每天的人员都不冲突，不能靠唯一索引阻止合并两份全表。
        race(form(initial, FIRST), form(initial, SECOND));
        assertEquals(7, db.queryForObject("select count(*) from care_rotation", Integer.class));
        String saved = revision();
        race(form(saved), form(saved, FIRST, SECOND));
        int count = db.queryForObject("select count(*) from care_rotation", Integer.class);
        assertTrue(count == 0 || count == 14);
    }

    private void race(String left, String right) throws Exception
    {
        AtomicInteger index = new AtomicInteger();
        var replies = CareFixture.concurrent(2, () -> {
            login(LIST, MANAGE);
            try
            {
                String body = index.getAndIncrement() == 0 ? left : right;
                JsonNode reply = json(write(body));
                if (reply.get("code").asInt() == 200) return JSON.readTree(body).get("rows");
                assertEquals("周排班已发生变化，请刷新后重新编辑。", reply.get("msg").asText());
                return null;
            }
            finally
            {
                clear();
            }
        });
        assertEquals(1, replies.stream().filter(java.util.Objects::nonNull).count());
        JsonNode winner = replies.get(0) == null ? replies.get(1) : replies.get(0);
        assertEquals(winner, json(mvc.perform(get(URL))).get("data").get("rows"));
    }
}
