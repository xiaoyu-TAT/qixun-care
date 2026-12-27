package com.zzyl.nursing.care;

import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.care.mapper.CareTaskMapper;
import com.zzyl.nursing.insights.brief.BriefWindow;
import com.zzyl.nursing.insights.brief.CareBriefService;
import com.zzyl.nursing.insights.brief.mapper.CareBriefMapper;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.*;

/** 只在当前流水线的临时实例运行。使用真实迁移和独立连接验证 InnoDB 行锁与跨日交接。 */
@EnabledIfEnvironmentVariable(named = "ZZYL_CI_RUN", matches = "[0-9a-f]{32}")
class CareWorkflowMysqlIT
{
    private static final LocalDateTime NOW = LocalDateTime.of(2027, 1, 12, 10, 0);

    @Test
    void executesOnceAfterConcurrentGenerationAndHandover() throws Exception
    {
        String port = System.getenv("ZZYL_DB_PORT");
        assertTrue(port != null && port.matches("[0-9]{1,5}"));
        verify(new DriverManagerDataSource("jdbc:mysql://127.0.0.1:" + port + "/zzyl?serverTimezone=Asia/Shanghai",
            "zzyl", System.getenv("ZZYL_DB_PASSWORD")));
    }

    void verify(DriverManagerDataSource source) throws Exception
    {
        var db = new JdbcTemplate(source);
        String run = System.getenv("ZZYL_CI_RUN");
        assertTrue(run != null && run.matches("[0-9a-f]{32}"));
        assertEquals(run, db.queryForObject("select id from ci_instance", String.class));
        long id = 70000000L + Long.parseLong(run.substring(0, 6), 16);
        prepare(db, id);
        admit(db, id, id);

        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(source);
        factory.setMapperLocations(new ClassPathResource("mapper/nursing/CareTaskMapper.xml"),
            new ClassPathResource("mapper/nursing/CareBriefMapper.xml"));
        var session = new SqlSessionTemplate(factory.getObject());
        var mapper = session.getMapper(CareTaskMapper.class);
        var briefs = new CareBriefService(session.getMapper(CareBriefMapper.class));
        var planner = new CarePlanner(mapper, 60);
        var care = new CareOperations(mapper);
        var tx = new TransactionTemplate(new DataSourceTransactionManager(source));
        var created = CareFixture.concurrent(4,
            () -> tx.execute(s -> planner.generate(id, NOW).getCreated()));
        assertEquals(2, created.stream().mapToInt(Integer::intValue).sum());
        String morning = "select id from care_task where check_in_id=? and scheduled_at=?";
        long first = db.queryForObject(morning, Long.class, id, NOW.withHour(7));
        assertEquals(1, db.queryForObject("select count(*) from care_reminder where task_id=? and kind=2", Integer.class, first));

        var assignment = new CareRequest.Assignment();
        assignment.setVersion(0);
        assignment.setUserId(id);
        assignment.setSaveDuty(true);
        tx.executeWithoutResult(s -> care.assign(first, id, assignment, NOW));
        // 周三、周四由替班员负责零点班。原岗仍是周二手工指定的护理员。
        long relief = id + 2;
        CareFixture.rotate(db, 0, id, id, id, id, relief, relief, id, id, id);
        LocalDateTime next = NOW.plusDays(1);
        var rescans = CareFixture.concurrent(4, () -> tx.execute(s -> planner.generate(id, next).getCreated()));
        assertEquals(2, rescans.stream().mapToInt(Integer::intValue).sum());
        long task = db.queryForObject(morning, Long.class, id, next.withHour(7));
        assertEquals(id, db.queryForObject("select user_id from care_duty where check_in_id=? and shift_no=0", Long.class, id));
        assertEquals(relief, db.queryForObject("select assignee_id from care_task where id=?", Long.class, task));
        assertEquals(relief, db.queryForObject("select to_user_id from care_transfer where task_id=? and kind=2",
            Long.class, task));
        assertNull(db.queryForObject("select assignee_id from care_task where check_in_id=? and scheduled_at=?",
            Long.class, id, next.withHour(20)));

        var handover = new CareRequest.Target();
        handover.setVersion(0);
        handover.setUserId(id + 1);
        tx.executeWithoutResult(s -> care.handover(task, relief, handover, next));
        db.update("update care_rotation set user_id=? where base_user_id=? and shift_no=0 and day_no=3", id, id);
        assertEquals(0, tx.execute(s -> planner.generate(id, next).getCreated()).intValue());
        assertEquals(relief, db.queryForObject("select assignee_id from care_task where id=? and version=1 "
            + "and pending_to_id=?", Long.class, task, id + 1));
        var shift = new BriefWindow("shift", id, next);
        var pending = briefs.read(shift, id + 1, false);
        assertEquals(1, pending.getCounts().getTransferring());
        assertEquals(1, pending.getCounts().getOverdue());
        assertTrue(pending.getSources().get(0).isTransferring());
        var confirm = new CareRequest();
        confirm.setVersion(1);
        tx.executeWithoutResult(s -> care.confirm(task, id + 1, confirm, next));
        var result = new CareRequest.Execution();
        result.setVersion(2);
        result.setAbnormal(false);
        assertThrows(ServiceException.class, () -> tx.executeWithoutResult(s -> care.execute(task, relief, result, next)));
        tx.executeWithoutResult(s -> care.execute(task, id + 1, result, next));
        assertEquals(id + 1, db.queryForObject("select executor_id from care_task where id=? and status=1", Long.class, task));
        assertEquals(2, care.history(task, id + 1, false, next).size());
        var records = briefs.read(new BriefWindow("week", id, next), id + 1, false);
        assertEquals(1, records.getCounts().getDone());
        assertEquals(1, records.getCounts().getLate());
        assertTrue(records.getSources().get(0).isLate());

        // 同一长者、同一床位再次入住，原排期仍保留，旧分工不会自动延续。
        db.update("update check_in set status=1 where id=?", id);
        assertEquals(3, tx.execute(s -> planner.generate(id, next).getClosed()).intValue());
        admit(db, id, id + 1);
        assertEquals(2, tx.execute(s -> planner.generate(id + 1, next).getCreated()).intValue());
        assertEquals(0, db.queryForObject("select count(assignee_id) from care_task where check_in_id=?", Integer.class, id + 1));
        assertTrue(care.list(new CareQuery(), id + 1, false, next).isEmpty());
        assertThrows(ServiceException.class, () -> briefs.read(shift, id + 1, false));
        assertThrows(ServiceException.class, () -> briefs.read(shift, id, true));

        // 新入住重新指定原岗，停用替班后仍生成任务，交给主管分配。
        mapper.saveDuty(id + 1, 0, id, id, next);
        db.update("update sys_user set status='1' where user_id=?", relief);
        assertEquals(2, tx.execute(s -> planner.generate(id + 1, next.plusDays(1)).getCreated()).intValue());
        assertEquals(0, db.queryForObject("select count(assignee_id) from care_task where check_in_id=?", Integer.class, id + 1));

        // 仅清除本例的模板。后续新任务恢复固定分工，已生成的待分配任务保持原样。
        assertEquals(7, db.update("delete from care_rotation where shift_no=0 and base_user_id=?", id));
        LocalDateTime afterClear = next.plusDays(2);
        assertEquals(2, tx.execute(s -> planner.generate(id + 1, afterClear).getCreated()).intValue());
        assertEquals(id, db.queryForObject("select assignee_id from care_task where check_in_id=? and scheduled_at=?",
            Long.class, id + 1, afterClear.withHour(7)));
        assertEquals(1, db.queryForObject("select count(assignee_id) from care_task where check_in_id=?", Integer.class, id + 1));
    }

    private void prepare(JdbcTemplate db, long id)
    {
        String name = "合成" + id;
        db.update("insert into floor(id,name) values(?,?)", id, name);
        db.update("insert into room_type(id,name,bed_count,price) values(?,?,1,0)", id, name);
        db.update("insert into room(id,floor_id,room_type_id,code) values(?,?,?,?)", id, id, id, name);
        db.update("insert into bed(id,room_id,bed_number,bed_status) values(?,?,?,1)", id, id, name);
        db.update("insert into elder(id,name,id_card_no,sex,birthday,bed_id) values(?,?,?,0,'1950-01-01',?)",
            id, name, name, id);
        db.update("insert into nursing_project(id,name,status) values(?,?,1)", id, name);
        db.update("insert into nursing_plan(id,plan_name,status) values(?,?,1)", id, name);
        db.update("insert into nursing_level(id,name,plan_id,fee) values(?,?,?,0)", id, name, id);
        db.update("insert into nursing_project_plan(plan_id,project_id,execute_time,execute_cycle,execute_frequency,"
            + "create_time,update_time) values(?,?,'07:00、20:00',0,2,'2027-01-01','2027-01-01')", id, id);
        for (long user : new long[] { id, id + 1, id + 2 })
        {
            db.update("insert into sys_user(user_id,user_name,nick_name) values(?,?,?)", user, "care" + user, "合成护理员");
            db.update("insert into sys_user_role(user_id,role_id) select ?,role_id from sys_role where role_key='iot_nurse'", user);
        }
    }

    private void admit(JdbcTemplate db, long elder, long stay)
    {
        String name = "合成" + elder;
        db.update("insert into check_in(id,elder_name,elder_id,id_card_no,start_date,end_date,nursing_level_name,"
            + "bed_id,bed_number,create_time) values(?,?,?,?,'2027-01-01','2027-02-01',?,?,?,'2027-01-01')",
            stay, name, elder, name, name, elder, name);
        db.update("insert into check_in_config(check_in_id,nursing_level_id,nursing_level_name,fee_start_date,"
            + "fee_end_date,nursing_fee,bed_fee) values(?,?,?,'2027-01-01','2027-02-01',0,0)", stay, elder, name);
        db.update("insert into contract(check_in_id,elder_id,elder_name,contract_name,contract_number,agreement_path,"
            + "third_party_name,third_party_phone,sign_date,start_date,end_date,status) "
            + "values(?,?,?,?,?,'ci','合成家属','ci','2027-01-01','2027-01-01','2027-02-01',1)",
            stay, elder, name, name, "合成合同" + stay);
    }
}
