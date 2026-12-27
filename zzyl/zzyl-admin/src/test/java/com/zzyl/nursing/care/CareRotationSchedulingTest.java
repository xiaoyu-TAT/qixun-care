package com.zzyl.nursing.care;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static com.zzyl.nursing.care.CareFixture.NOW;
import static com.zzyl.nursing.care.CareFixture.rotate;
import static org.junit.jupiter.api.Assertions.*;

class CareRotationSchedulingTest
{
    private CareFixture fixture;
    private CarePlanner planner;

    @BeforeEach
    void setup() throws Exception
    {
        fixture = new CareFixture();
        planner = new CarePlanner(fixture.mapper, 60);
    }

    private int generate(LocalDateTime now)
    {
        return fixture.transaction(() -> planner.generate(100L, now)).getCreated();
    }

    private void owners(Long... expected)
    {
        assertEquals(Arrays.asList(expected), fixture.db.queryForList(
            "select assignee_id from care_task order by scheduled_at, id", Long.class));
    }

    @Test
    void sundayNightAndMondayMidnightUseShanghaiTaskDayAndKeepTheFixedDuty()
    {
        var db = fixture.db;
        db.update("update nursing_project_plan set execute_time='00:00、08:00、23:59', execute_frequency=3 where project_id=21");
        db.update("insert into sys_user values(11,'戊',0,0)");
        db.update("insert into sys_user_role values(11,1)");
        fixture.mapper.saveDuty(100L, 0, 7L, 1L, NOW);
        fixture.mapper.saveDuty(100L, 1, 11L, 1L, NOW);
        fixture.mapper.saveDuty(100L, 2, 8L, 1L, NOW);
        rotate(db, 0, 7, 15, 8, 7, 7, 7, 7, 7, 7);
        rotate(db, 2, 8, 15, 7, 8, 8, 8, 8, 8, 8);

        // 上海周日的末班任务到期时已经是周一，不能按到期时间取人。
        var sunday = LocalDateTime.of(2027, 1, 17, 23, 59);
        assertEquals(3, generate(sunday));
        assertEquals(3, generate(sunday.plusMinutes(1)));
        owners(7L, 11L, 8L, 8L, 11L, 7L);
        assertEquals(List.of(7L, 11L, 8L), db.queryForList("select user_id from care_duty order by shift_no", Long.class));
        assertEquals(List.of(15L, 1L, 15L, 15L, 1L, 15L), db.queryForList(
            "select operator_id from care_transfer where kind=2 and confirmed_at is not null order by task_id", Long.class));
    }

    @Test
    void templateNeedsAStayDutyAndChecksTheActualWorkerOnly()
    {
        var db = fixture.db;
        rotate(db, 0, 7, 15, 7, 7, 8, 7, 7, 7, 7);
        assertEquals(2, generate(NOW));
        owners(null, null);

        fixture.mapper.saveDuty(100L, 0, 7L, 1L, NOW);
        db.update("update sys_user set status=1 where user_id=7");
        assertEquals(2, generate(NOW.plusDays(1)));
        assertEquals(2, generate(NOW.plusDays(2)));
        owners(null, null, 8L, null, null, null);
        assertEquals(List.of(8L, 9L), db.queryForList(
            "select nursing_id from nursing_elder where elder_id=3 order by nursing_id", Long.class));
    }

    @Test
    void invalidReliefNeverFallsBackToRestingBaseEvenIfTheBaseIsEligible()
    {
        var db = fixture.db;
        fixture.mapper.saveDuty(100L, 0, 7L, 1L, NOW);
        rotate(db, 0, 7, 15, 7, 8, 8, 8, 8, 8, 8);
        db.update("update sys_user set status=1 where user_id=8");
        assertEquals(2, generate(NOW));
        db.update("update sys_user set status=0, del_flag=2 where user_id=8");
        assertEquals(2, generate(NOW.plusDays(1)));
        db.update("update sys_user set del_flag=0 where user_id=8");
        db.update("insert into sys_role values(3,'iot_nurse',1,0)");
        db.update("update sys_user_role set role_id=3 where user_id=8");
        db.update("insert into sys_role_menu values(3,1),(3,2)");
        assertEquals(2, generate(NOW.plusDays(2)));
        db.update("update sys_role set status=0 where role_id=3");
        db.update("delete from sys_role_menu where role_id=3 and menu_id=2");
        assertEquals(2, generate(NOW.plusDays(3)));
        db.update("delete from sys_user where user_id=8");
        assertEquals(2, generate(NOW.plusDays(4)));
        assertEquals(0, db.queryForObject("select count(assignee_id) from care_task", Integer.class));
        assertEquals(0, db.queryForObject("select count(*) from care_transfer", Integer.class));
        assertEquals(7L, fixture.mapper.lockNurse(7L));
    }

    @Test
    void reliefSavedAsFixedDutyOnlyWorksTheirActualShiftAndCanRest()
    {
        var db = fixture.db;
        rotate(db, 0, 7, 15, 7, 8, 7, 7, 7, 7, 7);
        fixture.mapper.saveDuty(100L, 0, 8L, 1L, NOW);
        fixture.mapper.saveDuty(100L, 2, 8L, 1L, NOW);
        assertEquals(2, generate(NOW));
        assertEquals(2, generate(NOW.plusDays(1)));
        owners(8L, null, null, null);
        db.update("delete from care_rotation");
        assertEquals(2, generate(NOW.plusDays(2)));
        owners(8L, null, null, null, 8L, 8L);
    }

    @Test
    void missingDayOfAnExistingTemplateIsNotAnEmptyRoster()
    {
        fixture.mapper.saveDuty(100L, 0, 7L, 1L, NOW);
        rotate(fixture.db, 0, 7, 15, 7, 8, 7, 7, 7, 7, 7);
        fixture.db.update("delete from care_rotation where day_no=2");
        // 另一原岗的同班替班记录也不能补上缺失的原岗配置。
        rotate(fixture.db, 0, 8, 15, 8, 7, 8, 8, 8, 8, 8);
        assertEquals(2, generate(NOW));
        owners(null, null);
    }

    @Test
    void rescanAfterEditingTemplatePreservesHandoverAndManualAssignment() throws Exception
    {
        var db = fixture.db;
        fixture.mapper.saveDuty(100L, 0, 7L, 1L, NOW);
        rotate(db, 0, 7, 15, 7, 8, 7, 7, 7, 7, 7);
        assertEquals(2, generate(NOW));
        owners(8L, null);
        var care = new CareOperations(fixture.mapper);
        var handover = new CareRequest.Target();
        handover.setVersion(0);
        handover.setUserId(7L);
        var manual = new CareRequest.Assignment();
        manual.setVersion(0);
        manual.setUserId(8L);
        fixture.tx.executeWithoutResult(status -> {
            care.handover(1L, 8L, handover, NOW);
            care.assign(2L, 1L, manual, NOW);
        });

        db.update("update care_rotation set user_id=7 where day_no=2");
        db.update("update nursing_project_plan set execute_frequency=1,execute_time='07:30' where project_id=23");
        assertEquals(1, CareFixture.concurrent(4, () -> generate(NOW)).stream().mapToInt(Integer::intValue).sum());
        owners(8L, 7L, 8L);
        assertEquals(7L, db.queryForObject("select pending_to_id from care_task where id=1 and version=1", Long.class));
        var confirm = new CareRequest();
        confirm.setVersion(1);
        fixture.tx.executeWithoutResult(status -> care.confirm(1L, 7L, confirm, NOW));
        assertEquals(0, generate(NOW));
        owners(7L, 7L, 8L);
        assertEquals(List.of(2, 1, 0), db.queryForList("select version from care_task order by id", Integer.class));
        assertEquals(List.of(2, 1, 0, 2), db.queryForList("select kind from care_transfer order by id", Integer.class));
    }
}
