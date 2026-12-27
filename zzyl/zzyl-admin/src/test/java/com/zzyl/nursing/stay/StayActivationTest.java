package com.zzyl.nursing.stay;

import com.zzyl.nursing.care.CarePlanner;
import com.zzyl.nursing.care.mapper.CareTaskMapper;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import org.junit.jupiter.api.Test;
import org.quartz.CronExpression;
import static org.junit.jupiter.api.Assertions.*;

class StayActivationTest extends StayFixture
{
    @Test
    void standardJobActivatesNineOClockArrivalsBeforeTheCareScan() throws Exception
    {
        db.execute("create table sys_job(job_name varchar,job_group varchar,invoke_target varchar,cron_expression varchar,"
            + " misfire_policy varchar,concurrent varchar,status varchar,create_by varchar,create_time timestamp,"
            + " remark varchar,update_time timestamp,update_by varchar)");
        for (String command : migration("13-contract-jobs").split(";"))
            if (command.stripLeading().startsWith("INSERT INTO sys_job")) db.execute(command);
        db.update("update sys_job set status='1' where invoke_target like 'contractTask%'");
        db.update("insert into sys_job select job_name,job_group,invoke_target,'0 15 * * * ?',misfire_policy,"
            + " concurrent,'0',create_by,create_time,remark,update_time,update_by from sys_job"
            + " where invoke_target like 'contractTask%'");
        for (String command : migration("37-stay-lifecycle").split(";"))
        {
            if (!command.stripLeading().startsWith("UPDATE sys_job")) continue;
            assertEquals(1, db.update(command));
            assertEquals(0, db.update(command));
        }
        assertEquals("0 15 * * * ?", db.queryForObject("select cron_expression from sys_job where status='0'", String.class));
        String rule = db.queryForObject("select cron_expression from sys_job where invoke_target like 'contractTask%'"
            + " and status='1'", String.class);
        var due = LocalDateTime.of(2027, 1, 12, 9, 0).atZone(ZoneId.systemDefault());
        var next = new CronExpression(rule).getNextValidTimeAfter(Date.from(due.minusSeconds(1).toInstant()));
        assertTrue(next.before(Date.from(due.plusSeconds(35).toInstant())), "09:00 生效后首轮护理扫描前应刷新合同");
    }

    @Test
    void onlyCurrentStayIsVisibleWhileReservationAndExpiredStayKeepTheirBed()
    {
        assertVisible(true);
        db.update("update check_in set start_date=?", now.plusHours(1));
        assertVisible(false);
        db.update("update check_in set start_date=?, end_date=?", now.minusDays(2), now.minusHours(1));
        assertVisible(false);
        db.update("update check_in set end_date=?", now.plusDays(1));
        db.update("update contract set status=3");
        assertVisible(false);
        db.update("update contract set status=1");
        db.update("update elder set bed_id=8");
        assertVisible(false);
        db.update("update elder set bed_id=6");
        db.update("update bed set bed_status=0 where id=6");
        assertNull(health.scope(1L, "watch"));
        assertNull(stays.activeByBed(6L));
    }

    @Test
    void firstDayIsGeneratedOnceWithinTheInclusiveWindow() throws Exception
    {
        LocalDateTime start = now.toLocalDate().atTime(9, 0);
        LocalDateTime end = start.plusHours(11);
        db.update("update check_in set start_date=?, end_date=?", start, end);
        db.update("update contract set status=0, start_date=?, end_date=?", start, end);
        String careSchema = migration("31-care-tasks") + migration("44-care-rotation");
        for (String statement : careSchema.split(";"))
            if (!statement.isBlank()) db.execute(statement);
        db.execute("create table check_in_config(check_in_id bigint, nursing_level_id bigint)");
        db.execute("create table nursing_level(id bigint, plan_id bigint, status int)");
        db.execute("create table nursing_plan(id bigint, plan_name varchar, status int)");
        db.execute("create table nursing_project(id bigint, name varchar, status int)");
        db.execute("create table nursing_project_plan(plan_id bigint, project_id bigint, execute_time varchar,"
            + "execute_cycle int, execute_frequency int, create_time timestamp, update_time timestamp)");
        db.update("insert into check_in_config values(100, 9)");
        db.update("insert into nursing_level values(9, 11, 1)");
        db.update("insert into nursing_plan values(11,'合成计划',1)");
        db.update("insert into nursing_project values(21,'合成项目',1)");
        db.update("insert into nursing_project_plan values (11,21,'08:59、09:00、20:00、20:01',0,4,null,null)");
        db.execute("create table sys_user(user_id bigint, status int, del_flag int)");
        db.execute("create table sys_user_role(user_id bigint, role_id bigint)");
        db.execute("create table sys_role(role_id bigint, role_key varchar, status int, del_flag int)");
        db.execute("create table sys_role_menu(role_id bigint, menu_id bigint)");
        db.execute("create table sys_menu(menu_id bigint, perms varchar, status int)");
        var tasks = sql.getMapper(CareTaskMapper.class);
        var planner = new CarePlanner(tasks, 60);
        assertEquals(0, contracts.activateDueContracts(start.minusSeconds(1)));
        assertNull(tasks.activeStay(100L, start.minusSeconds(1)));
        assertEquals(1, contracts.activateDueContracts(start));
        assertNotNull(tasks.activeStay(100L, start));
        assertEquals(2, tx.execute(t -> planner.generate(100L, start.plusSeconds(35))).getCreated());
        assertEquals(java.util.List.of(start, end),
            db.queryForList("select scheduled_at from care_task order by scheduled_at", LocalDateTime.class));
        assertEquals(0, contracts.expireContracts(end));
        assertNotNull(tasks.activeStay(100L, end));
        assertEquals(0, tx.execute(t -> planner.generate(100L, end)).getCreated());
        assertEquals(1, contracts.expireContracts(end.plusSeconds(1)));
        assertNull(tasks.activeStay(100L, end.plusSeconds(1)));
        assertEquals(0, db.queryForObject("select status from check_in", Integer.class));
        db.update("update contract set status=3");
        assertEquals(0, contracts.activateDueContracts(start));
        assertEquals(0, contracts.expireContracts(end.plusSeconds(1)));
        assertNull(tasks.activeStay(100L, start));
    }

    @Test
    void remindersAreCalendarDaysAndExpiredIsStillRegistered()
    {
        for (int days : new int[]{31,30,8,7,0,-1})
        {
            db.update("update contract set end_date=?", now.toLocalDate().plusDays(days).atTime(23,59,59));
            db.update("update check_in set end_date=?", now.plusDays(60));
            assertEquals(days >= 0 && days <= 30, !stays.search(null,null,false,"DUE30").isEmpty());
            assertEquals(days >= 0 && days <= 7, !stays.search(null,null,false,"DUE7").isEmpty());
            assertEquals(days < 0 ? "EXPIRED" : "ACTIVE", stays.search(null,null,false,"OPEN").get(0).getStayState());
        }
    }

    private void assertVisible(boolean expected)
    {
        assertAll(
            () -> assertEquals(expected, stays.activeByBed(6L) != null),
            () -> assertEquals(expected, !stays.pageQuery(null, null, false).isEmpty()),
            () -> assertEquals(expected, !assistant.candidates(3L, null, 1).isEmpty()),
            () -> assertEquals(expected, health.scope(1L, "watch") != null),
            () -> assertEquals(1, db.queryForObject("select bed_status from bed where id=6", Integer.class)));
    }
}
