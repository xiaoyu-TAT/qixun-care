package com.zzyl.nursing.iot;

import com.zzyl.common.exception.ServiceException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AlertPolicyTest
{
    private final AlertRule rule = new AlertRule();
    private final LocalDateTime time = LocalDateTime.of(2026, 3, 2, 22, 0);

    @Test
    void handlesCrossMidnightWindowsAndInclusiveBoundaries()
    {
        rule.setAlertEffectivePeriod("22:00:00~06:00:00");
        assertTrue(AlertPolicy.inPeriod(rule, time));
        assertTrue(AlertPolicy.inPeriod(rule, time.plusHours(8)));
        assertFalse(AlertPolicy.inPeriod(rule, time.plusHours(8).plusSeconds(1)));
        assertFalse(AlertPolicy.inPeriod(rule, time.minusSeconds(1)));
        rule.setAlertEffectivePeriod("26:00:00~08:00:00");
        assertThrows(ServiceException.class, () -> AlertPolicy.inPeriod(rule, time));
    }

    @Test
    void comparesNumbersWithScaleAndBooleanStatesWithoutEvaluatingInput()
    {
        rule.setOperator(">=");
        rule.setValue(new BigDecimal("55.0"));
        assertTrue(AlertPolicy.matches(rule, "55"));
        assertFalse(AlertPolicy.matches(rule, "54.99"));
        assertFalse(AlertPolicy.matches(rule, "invalid"));
        rule.setOperator("=");
        rule.setValue(BigDecimal.ONE);
        assertTrue(AlertPolicy.matches(rule, "true"));
        assertFalse(AlertPolicy.matches(rule, "false"));
        rule.setOperator("unsupported");
        assertThrows(ServiceException.class, () -> AlertPolicy.matches(rule, "1"));
    }

    @Test
    void requiresDistinctAdjacentMinutesAndTheCurrentFinalReading()
    {
        rule.setDuration(2);
        rule.setOperator(">=");
        rule.setValue(BigDecimal.valueOf(55));
        rule.setAlertEffectivePeriod("22:00:00~06:00:00");
        AlertRecord first = new AlertRecord();
        first.setAlarmTime(time.plusSeconds(59));
        first.setDataValue("60");
        AlertRecord last = new AlertRecord();
        LocalDateTime at = time.plusMinutes(1).plusNanos(123000000);
        last.setAlarmTime(at);
        last.setDataValue("56");
        List<AlertRecord> minutes = List.of(first, last);
        assertTrue(AlertPolicy.continuous(rule, minutes, time, 2));
        assertFalse(AlertPolicy.continuous(rule, List.of(last), time, 2));
        assertFalse(AlertPolicy.continuous(rule, List.of(last, last), time, 2));
        assertFalse(AlertPolicy.continuous(rule, minutes, time.minusMinutes(1), 2));
        first.setDataValue("20");
        assertFalse(AlertPolicy.continuous(rule, minutes, time, 2));
        first.setDataValue("70");
        first.setAlarmTime(time.minusMinutes(1));
        assertFalse(AlertPolicy.continuous(rule, minutes, time, 2));
    }

    @Test
    void normalizesRulePeriodsToSecondPrecision()
    {
        assertEquals("00:00:00~23:59:59", AlertPolicy.period("00:00:00~23:59:59"));
        assertEquals("21:30:00~06:15:00", AlertPolicy.period("21:30~06:15"));
        assertThrows(ServiceException.class, () -> AlertPolicy.period("13:45"));
    }
}
