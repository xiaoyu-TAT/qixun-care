package com.zzyl.nursing.care;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CareScheduleTest
{
    // 周六、月末，便于核对跨月和短月的兼容约定。
    private final LocalDate anchor = LocalDate.of(2026, 1, 31);

    @Test
    void dailyTimesSupportExistingFormatAndAreSorted()
    {
        assertEquals(List.of(LocalTime.of(7, 0)), at(anchor, 0, 1, "07:00:00"));
        assertEquals(List.of(LocalTime.of(8, 0), LocalTime.of(18, 1, 5)),
            at(anchor.plusDays(1), 0, 2, " 18:01:05、8:00 "));
    }

    @Test
    void singleTimeFollowsAdmissionWeekdayOrMonthEnd()
    {
        assertEquals(List.of(LocalTime.NOON), at(anchor.plusWeeks(1), 1, 1, "12:00"));
        assertTrue(at(anchor.plusDays(1), 1, 1, "12:00").isEmpty());
        assertEquals(List.of(LocalTime.NOON), at(anchor.plusMonths(1), 2, 1, "12:00"));
        assertTrue(at(LocalDate.of(2026, 3, 28), 2, 1, "12:00").isEmpty());
        assertEquals(List.of(LocalTime.NOON), at(anchor.plusMonths(2), 2, 1, "12:00"));
    }

    @Test
    void explicitWeeklyAndMonthlySchedulesRespectTheirOwnDates()
    {
        assertEquals(List.of(LocalTime.of(8, 30)), at(anchor.plusDays(2), 1, 3, "1/3@08:30,5@10:00"));
        assertTrue(at(anchor, 1, 3, "1/3@08:30,5@10:00").isEmpty());
        assertEquals(List.of(LocalTime.of(10, 0)), at(anchor, 2, 2, "1/31@10:00"));
        assertTrue(at(anchor.plusMonths(1), 2, 2, "1/31@10:00").isEmpty());
    }

    @Test
    void previewUsesShanghaiCalendarDaysAndFindsTheNextRealSlot()
    {
        var now = LocalDate.of(2026, 2, 27).atTime(9, 0);
        var byAdmission = CareSchedule.preview(anchor, now, 2, 1, "08:00");
        assertEquals("2026-01-31", byAdmission.getReferenceDay());
        assertEquals(3, byAdmission.getDays().size());
        assertEquals("2026-02-28 08:00", byAdmission.getNext());
        assertEquals(List.of("08:00"), byAdmission.getDays().get(1).getTimes());
        var explicit = CareSchedule.preview(anchor, now, 2, 1, "31@08:00");
        assertEquals("2026-03-31 08:00", explicit.getNext());
        assertTrue(explicit.getDays().stream().allMatch(day -> day.getTimes().isEmpty()));
        assertEquals("2026-02-28 08:00", CareSchedule.preview(anchor, now, 1, 1, "08:00").getNext());
        assertEquals("2026-02-27 18:00", CareSchedule.preview(anchor, now, 0, 2, "18:00、08:00").getNext());
        assertEquals("2026-02-27 09:00", CareSchedule.preview(anchor, now, 0, 1, "09:00").getNext());
        assertNotNull(CareSchedule.preview(anchor, now, 2, 2, "31/31@08:00").getError());
    }

    @Test
    void ambiguousOrInvalidInputNeverCreatesAnInventedTime()
    {
        for (String expression : List.of("下午", "24:00", "12:45:60", "08:00,08:00:00", "12:00,", "1@12:00", "8:00"))
            assertThrows(IllegalArgumentException.class, () -> at(anchor, 0, 2, expression));
        assertThrows(IllegalArgumentException.class, () -> at(anchor, 1, 1, "8@08:00"));
        assertThrows(IllegalArgumentException.class, () -> at(anchor, 2, 1, "32@08:00"));
        assertThrows(IllegalArgumentException.class, () -> at(anchor, 1, 2, "2/2@08:00"));
        assertThrows(IllegalArgumentException.class, () -> at(anchor, 3, 1, "08:00"));
    }

    private List<LocalTime> at(LocalDate day, int cycle, int frequency, String expression)
    {
        return CareSchedule.times(anchor, day, cycle, frequency, expression);
    }
}
