package com.zzyl.nursing.care;

import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static com.zzyl.nursing.care.CareFixture.NOW;
import static org.junit.jupiter.api.Assertions.*;

class CareReminderTest
{
    private CareFixture fixture;
    private static final LocalDateTime DUE = NOW.withHour(8);

    @BeforeEach
    void setup() throws Exception
    {
        fixture = new CareFixture();
        fixture.mapper.saveDuty(100L, 0, 7L, 1L, NOW.minusDays(1));
        scan(DUE.minusSeconds(1));
    }

    private void scan(LocalDateTime now)
    {
        fixture.transaction(() -> new CarePlanner(fixture.mapper, 60).generate(100L, now));
    }

    private void complete(boolean abnormal)
    {
        var form = new CareRequest.Execution();
        form.setVersion(0);
        form.setAbnormal(abnormal);
        form.setNote("合成记录");
        fixture.transaction(() -> {
            new CareOperations(fixture.mapper).execute(1L, 7L, form, DUE.minusSeconds(1));
            return true;
        });
    }

    @Test
    void concurrentScansCreateOneReminderAtTheFirstDueSecond() throws Exception
    {
        assertEquals(0, count());
        CareFixture.concurrent(8, () -> { scan(DUE); return true; });
        scan(NOW);
        assertEquals(1, count());
        assertEquals(DUE, fixture.db.queryForObject("select created_at from care_reminder where kind=2", LocalDateTime.class));
    }

    @Test
    void exceptionIsRecordedAtExecutionAndDoesNotTriggerAnOverdueReminder()
    {
        complete(true);
        assertEquals(1, count());
        scan(NOW);
        assertEquals(1, fixture.db.queryForObject("select kind from care_reminder", Integer.class));
    }

    @Test
    void reminderFailureRollsBackException()
    {
        fixture.db.execute("alter table care_reminder add constraint reject_test check (kind <> 1)");
        assertThrows(RuntimeException.class, () -> complete(true));
        assertEquals(0, fixture.db.queryForObject("select status from care_task where id=1", Integer.class));
    }

    @Test
    void completedOrVoidedTaskDoesNotCreateAnOverdueReminder()
    {
        complete(false);
        scan(NOW);
        fixture.db.update("update check_in set status=1");
        scan(NOW.plusDays(1));
        assertEquals(0, count());
    }

    private int count()
    {
        return fixture.db.queryForObject("select count(*) from care_reminder", Integer.class);
    }
}
