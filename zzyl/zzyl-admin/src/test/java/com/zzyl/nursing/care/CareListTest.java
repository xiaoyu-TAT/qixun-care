package com.zzyl.nursing.care;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static com.zzyl.nursing.care.CareFixture.NOW;
import static org.junit.jupiter.api.Assertions.*;

class CareListTest
{
    private CareFixture fixture;
    private final CareQuery query = new CareQuery();

    @BeforeEach
    void setup() throws Exception
    {
        fixture = new CareFixture();
        fixture.mapper.saveDuty(100L, 0, 7L, 1L, NOW.minusDays(1));
        fixture.transaction(() -> new CarePlanner(fixture.mapper, 60).generate(100L, NOW));
    }

    @Test
    void staffCanOnlySeeTheirOwnOrIncomingTasksAndOnlyDuringAnAuthorizedStay()
    {
        var rows = fixture.mapper.list(query, 7L, false, NOW);
        assertEquals(1, rows.size());
        assertEquals("合成长者", rows.get(0).getElderName());
        assertEquals("S-1", rows.get(0).getBedNumber());
        assertEquals("甲", rows.get(0).getAssigneeName());
        assertTrue(rows.get(0).isMine());
        assertTrue(rows.get(0).isOverdue());
        assertEquals(0, rows.get(0).getVersion());
        assertTrue(fixture.mapper.list(query, 8L, false, NOW).isEmpty());
        fixture.db.update("update care_task set pending_to_id = 8 where id=1");
        query.setView("incoming");
        assertTrue(fixture.mapper.list(query, 8L, false, NOW).get(0).isIncoming());
        assertTrue(fixture.mapper.list(query, 7L, false, NOW).isEmpty());
        fixture.db.update("update check_in set status=1");
        assertTrue(fixture.mapper.list(query, 8L, false, NOW).isEmpty());
    }

    @Test
    void filtersManagersAndStaffByDateShiftStatusAndNames()
    {
        assertEquals(2, fixture.mapper.list(query, 1L, true, NOW).size());
        query.setView("unassigned");
        assertEquals(1, fixture.mapper.list(query, 1L, true, NOW).size());
        assertTrue(fixture.mapper.list(query, 7L, false, NOW).isEmpty());
        query.setView("pending");
        query.setDay(NOW.toLocalDate());
        query.setShift(0);
        query.setElderName("成长");
        query.setAssigneeName("甲");
        assertEquals(1, fixture.mapper.list(query, 1L, true, NOW).size());
        query.setStatus(1);
        assertTrue(fixture.mapper.list(query, 1L, true, NOW).isEmpty());
        query.setStatus(null);
        query.setDay(NOW.plusDays(1).toLocalDate());
        assertTrue(fixture.mapper.list(query, 1L, true, NOW).isEmpty());
    }

    @Test
    void deadlineChangesTheListAndReminderFilterBeforeNextScan()
    {
        // 早上已生成晚间任务，模拟下一次超时扫描尚未执行。
        var due = NOW.withHour(21);
        query.setShift(2);
        var task = fixture.mapper.list(query, 1L, true, due.minusSeconds(1)).get(0);
        assertFalse(task.isOverdue());
        assertTrue(fixture.mapper.list(query, 1L, true, due).get(0).isOverdue());
        query.setView("reminders");
        assertTrue(fixture.mapper.list(query, 1L, true, due.minusSeconds(1)).isEmpty());
        assertEquals(1, fixture.mapper.list(query, 1L, true, due).size());
        assertEquals(0, fixture.db.queryForObject(
            "select count(*) from care_reminder where task_id=?", Integer.class, task.getId()));
        fixture.transaction(() -> new CarePlanner(fixture.mapper, 60).generate(100L, due.plusMinutes(1)));
        assertEquals(1, fixture.mapper.list(query, 1L, true, due.plusMinutes(1)).size());
        assertEquals(1, fixture.db.queryForObject(
            "select count(*) from care_reminder where task_id=? and kind=2", Integer.class, task.getId()));
    }

    @Test
    void overdueAlertIsOnlyDisplayedWhileOpenAndRoleStillActive()
    {
        query.setView("reminders");
        assertEquals(1, fixture.mapper.list(query, 7L, false, NOW).size());
        fixture.db.update("update sys_user set status=1 where user_id=7");
        assertTrue(fixture.mapper.list(query, 7L, false, NOW).isEmpty());
        fixture.db.update("update care_task set status=1 where id=1");
        assertTrue(fixture.mapper.list(query, 1L, true, NOW).isEmpty());
        fixture.db.update("update care_task set status=2 where id=1");
        fixture.db.update("insert into care_reminder(task_id,kind) values(1,1)");
        assertEquals(1, fixture.mapper.list(query, 1L, true, NOW).size());
    }
}
