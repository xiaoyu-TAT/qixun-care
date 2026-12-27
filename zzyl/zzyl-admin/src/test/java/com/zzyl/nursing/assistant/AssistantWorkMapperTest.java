package com.zzyl.nursing.assistant;

import com.zzyl.nursing.assistant.data.mapper.AssistantWorkMapper;
import com.zzyl.nursing.assistant.mapper.AssistantAccessMapper;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import static org.junit.jupiter.api.Assertions.*;

class AssistantWorkMapperTest
{
    private final SingleConnectionDataSource source = new SingleConnectionDataSource(
        "jdbc:h2:mem:;MODE=MySQL;DATABASE_TO_UPPER=FALSE", true);
    private final JdbcTemplate db = new JdbcTemplate(source);
    private final LocalDateTime now = LocalDateTime.parse("2028-02-29T00:05:00");
    private final LocalDateTime start = now.toLocalDate().atStartOfDay();
    private AssistantWorkMapper mapper;

    @BeforeEach
    void setup() throws Exception
    {
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(source);
        factory.setMapperLocations(new ClassPathResource("mapper/nursing/AssistantWorkMapper.xml"));
        mapper = new SqlSessionTemplate(factory.getObject()).getMapper(AssistantWorkMapper.class);
        db.execute("create table elder(id bigint, name varchar, status int, bed_id bigint)");
        db.execute("create table bed(id bigint, bed_status int)");
        db.execute("create table check_in(id bigint, elder_id bigint, bed_id bigint, status int, "
            + "create_time timestamp, start_date timestamp, end_date timestamp)");
        db.execute("create table contract(id bigint, check_in_id bigint, elder_id bigint, status int, "
            + "start_date timestamp, end_date timestamp)");
        for (int id = 1; id <= 5; id++)
        {
            db.update("insert into elder values (?, '合成长者', 1, ?)", id, id);
            db.update("insert into bed values (?,1)", id);
            db.update("insert into check_in values (?,?,?,0,?,?,?)", id, id, id, start, start, start.plusYears(1));
            db.update("insert into contract values (?,?,?,1,?,?)", id, id, id, start, start.plusDays(id));
        }
    }

    @AfterEach
    void close()
    {
        source.destroy();
    }

    private List<Long> ids(List<Map<String, Object>> rows)
    {
        return rows.stream().map(r -> ((Number) r.get("id")).longValue()).collect(Collectors.toList());
    }

    @Test
    void reapplyingMenuPreservesDisabledPermissionsAndNeverGrantsRoles() throws Exception
    {
        db.execute("create table sys_menu(menu_id bigint auto_increment primary key, menu_name varchar, parent_id bigint,"
            + "order_num int, path varchar, component varchar, menu_type char, perms varchar, create_by varchar,"
            + "create_time timestamp, status char default '0')");
        db.execute("insert into sys_menu(component, menu_type, perms) values "
            + "('nursing/assistant/index','C','nursing:assistant:chat')");
        db.execute("create table sys_role_menu(role_id bigint, menu_id bigint)");
        db.execute("create table sys_user(user_id bigint, status char, del_flag char)");
        db.execute("create table sys_role(role_id bigint, status char, del_flag char)");
        db.execute("create table sys_user_role(user_id bigint, role_id bigint)");
        db.execute("insert into sys_user values (27,'0','0')");
        db.execute("insert into sys_role values (14,'0','0')");
        db.execute("insert into sys_user_role values (27,14)");
        String script = Files.readString(Paths.get("../sql/42-assistant-tools.sql"))
            .replaceAll("(?m)^--.*$", "").replace("SET NAMES utf8mb4;", "").replace("START TRANSACTION;", "");
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(source);
        var sessions = factory.getObject();
        sessions.getConfiguration().addMapper(AssistantAccessMapper.class);
        var access = new SqlSessionTemplate(sessions).getMapper(AssistantAccessMapper.class);
        for (int pass = 0; pass < 2; pass++)
        {
            for (String sql : script.split(";")) if (!sql.isBlank()) db.execute(sql);
            assertEquals(3, db.queryForObject("select count(*) from sys_menu where parent_id=1", Integer.class));
            assertFalse(access.allowed(27L, "nursing:assistant:alerts"));
            if (pass == 0)
            {
                assertEquals(0, db.queryForObject("select count(*) from sys_role_menu", Integer.class));
                db.execute("insert into sys_role_menu select 14, menu_id from sys_menu");
                assertTrue(access.allowed(27L, "nursing:assistant:alerts"));
                db.execute("update sys_menu set status='1' where perms='nursing:assistant:alerts'");
            }
        }
        assertTrue(access.allowed(27L, "nursing:assistant:contracts"));
        db.execute("update sys_user set status='1'");
        assertFalse(access.allowed(27L, "nursing:assistant:contracts"));
    }

    @Test
    void includesExpiryNowButExcludesNextWindowInactiveAndMismatchedStays()
    {
        var end = start.plusDays(30);
        db.update("update contract set end_date = ? where id = 1", now);
        db.update("update contract set end_date = ? where id = 2", end);
        db.update("update contract set status = 3 where id = 3");
        db.update("update elder set bed_id = 42 where id = 4");
        assertEquals(List.of(1L, 5L), ids(mapper.contracts(null, now, end, 21)));
        assertEquals(List.of(5L), ids(mapper.contracts(5L, now, end, 21)));
        db.update("update check_in set status = 1 where id = 5");
        assertTrue(mapper.contracts(null, now.plusSeconds(1), end, 21).isEmpty());
    }

    @Test
    void alertsRequireRecipientAndIncludeBothPendingAndClaimed()
    {
        db.execute("create table alert_data(id bigint, elder_id bigint, type int, status int, create_time timestamp)");
        db.execute("create table alert_recipient(alert_id bigint, user_id bigint)");
        db.update("insert into alert_data values (1,0,1,0,?),(2,1,0,1,?),(3,2,0,2,?),(4,1,0,0,?)",
            now, now, now, now);
        db.execute("insert into alert_recipient values (1,27),(2,27),(3,27),(4,28)");
        assertEquals(List.of(3L, 1L), ids(mapper.alerts(27, null, 21)));
        assertEquals(List.of(3L), ids(mapper.alerts(27, 2L, 21)));
        assertTrue(mapper.alerts(1, null, 21).isEmpty());
    }

    @Test
    void staffCanReadOnlyOwnOrIncomingTasksWhileEligible()
    {
        db.execute("create table sys_user_role(user_id bigint, role_id bigint)");
        db.execute("create table sys_role(role_id bigint, role_key varchar, status char, del_flag char)");
        db.execute("insert into sys_role values (1,'iot_nurse','0','0')");
        db.execute("insert into sys_user_role values (27,1)");
        db.execute("create table care_task(id bigint, elder_id bigint, check_in_id bigint, status int, "
            + "scheduled_at timestamp, assignee_id bigint, pending_to_id bigint, project_name varchar)");
        db.update("insert into care_task values (1,1,1,0,?,27,null,'合成甲'), (2,2,2,1,?,28,27,'合成乙'),"
            + "(3,1,1,0,?,28,null,'合成丙'),(4,2,2,3,?,27,null,'作废'),(5,1,1,0,?,27,null,'次日')",
            start, now, now, now, start.plusDays(1));
        assertEquals(List.of(1L, 2L), ids(mapper.tasks(27, false, null, now, start, start.plusDays(1), 21)));
        db.execute("update sys_role set status = '1'");
        assertTrue(mapper.tasks(27, false, null, now, start, start.plusDays(1), 21).isEmpty());
        assertEquals(List.of(1L, 3L), ids(mapper.tasks(27, true, 1L, now, start, start.plusDays(1), 21)));
        db.execute("update bed set bed_status = 0 where id = 1");
        assertEquals(List.of(2L), ids(mapper.tasks(27, true, null, now, start, start.plusDays(1), 21)));
    }
}
