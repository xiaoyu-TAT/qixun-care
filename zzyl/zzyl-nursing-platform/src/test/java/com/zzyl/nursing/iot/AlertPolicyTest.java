package com.zzyl.nursing.iot;

import com.zzyl.common.exception.ServiceException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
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
    void countsDistinctConsecutiveMinutesAndResetsAtAGap()
    {
        assertEquals(1, AlertPolicy.count(null, 400));
        assertEquals(2, AlertPolicy.count("399:1", 400));
        assertEquals(2, AlertPolicy.count("400:2", 400));
        assertEquals(1, AlertPolicy.count("397:3", 400));
        assertEquals(1, AlertPolicy.count("bad", 400));
    }

    @Test
    void normalizesRulePeriodsToSecondPrecision()
    {
        assertEquals("00:00:00~23:59:59", AlertPolicy.period("00:00:00~23:59:59"));
        assertEquals("21:30:00~06:15:00", AlertPolicy.period("21:30~06:15"));
        assertThrows(ServiceException.class, () -> AlertPolicy.period("13:45"));
    }
}
