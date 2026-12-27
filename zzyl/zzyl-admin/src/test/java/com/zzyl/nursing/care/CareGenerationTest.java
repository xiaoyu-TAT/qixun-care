package com.zzyl.nursing.care;

import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static com.zzyl.nursing.care.CareFixture.NOW;
import static org.junit.jupiter.api.Assertions.*;

class CareGenerationTest
{
    private CareFixture fixture;
    private CarePlanner planner;

    @BeforeEach
    void setup() throws Exception
    {
        fixture = new CareFixture();
        planner = new CarePlanner(fixture.mapper, 60);
    }

    private CarePlanner.Result generate(LocalDateTime now)
    {
        return fixture.transaction(() -> planner.generate(100L, now));
    }

    @Test
    void catchesMissedMorningScanAndDoesNotGuessAmbiguousFrequencies()
    {
        assertEquals(java.util.List.of(100L), fixture.mapper.stays(NOW));
        var result = generate(NOW);
        assertEquals(2, result.getCreated());
        assertEquals(java.util.Set.of("合成计划 · 日期待定"), result.getInvalid());
        var db = fixture.db;
        assertEquals(java.util.List.of(0, 2), db.queryForList("select shift_no from care_task order by id", Integer.class));
        assertEquals(NOW.withHour(8), db.queryForObject("select min(due_at) from care_task", LocalDateTime.class));
        db.update("update nursing_project_plan set execute_time='06:00,21:00' where project_id=21");
        db.update("update nursing_project set name='修改名称' where id=21");
        assertEquals(0, generate(NOW).getCreated());
        assertEquals(2, db.queryForObject("select count(*) from care_task where project_name='早晚照护'", Integer.class));
        assertEquals(2, generate(NOW.plusDays(1)).getCreated());
    }

    @Test
    void onlyGeneratesAfterStayCreationAndBeforeEndThenVoidsOpenTasks()
    {
        fixture.db.update("update check_in set create_time=?", NOW);
        assertEquals(1, generate(NOW).getCreated());
        LocalDateTime end = NOW.plusDays(1);
        fixture.db.update("update check_in set end_date=?", end);
        assertEquals(1, generate(end).getCreated());
        assertEquals(2, generate(end.plusSeconds(1)).getClosed());
        assertEquals(2, fixture.db.queryForObject("select count(*) from care_task where status=3", Integer.class));
    }

    @Test
    void currentResidentAndEffectiveContractAreBothRequired()
    {
        fixture.db.update("update contract set status=2");
        assertEquals(0, generate(NOW).getCreated());
        fixture.db.update("update contract set status=1");
        fixture.db.update("update elder set bed_id=66");
        assertEquals(0, generate(NOW).getCreated());
    }

    @Test
    void warmScanDoesNotReadDutiesButStillFindsNewProjectsAndYesterdayOverdue() throws Exception
    {
        fixture.db.execute("set query_statistics true");
        assertEquals(2, generate(NOW).getCreated());
        assertEquals(0, generate(NOW.plusMinutes(1)).getCreated());
        assertEquals(1, fixture.db.queryForObject("select sum(execution_count) from information_schema.query_statistics "
            + "where sql_statement like '%from care_duty d%'", Integer.class));
        fixture.db.update("update nursing_project_plan set execute_frequency=1 where project_id=23");
        assertEquals(1, generate(NOW.plusHours(1)).getCreated());
        assertEquals(3, generate(NOW.plusDays(1).withHour(0)).getCreated());
        assertEquals(3, fixture.db.queryForObject("select count(*) from care_reminder", Integer.class));
    }

    @Test
    void concurrentScansProduceExactlyOneSet() throws Exception
    {
        int total = CareFixture.concurrent(8, () -> generate(NOW).getCreated()).stream().mapToInt(i -> i).sum();
        assertEquals(2, total);
        assertEquals(2, fixture.db.queryForObject("select count(*) from care_task", Integer.class));
    }
}
