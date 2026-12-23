package com.zzyl.nursing.iot;

import com.zzyl.nursing.iot.mapper.AlertMapper;
import com.zzyl.nursing.iot.mapper.AlertRuleMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import static org.mockito.Mockito.*;

class AlertEngineTest
{
    private final AlertRuleMapper rules = mock(AlertRuleMapper.class);
    private final AlertMapper alerts = mock(AlertMapper.class);
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final AlertService service = mock(AlertService.class);
    private final AlertEngine engine = new AlertEngine(rules, alerts, redis, service);
    private final LocalDateTime start = LocalDateTime.of(2026, 3, 1, 14, 0);
    private final AlertRule rule = new AlertRule();
    private final AlertRecord sample = new AlertRecord();

    @BeforeEach
    @SuppressWarnings("unchecked")
    void givenRuleAndSensor()
    {
        rule.setId(1L);
        rule.setRevision(1);
        rule.setProductKey("product");
        rule.setFunctionId("temp");
        rule.setModuleId("env");
        rule.setOperator(">=");
        rule.setValue(BigDecimal.valueOf(55));
        rule.setAlertDataType(1);
        rule.setAlertEffectivePeriod("00:00:00~23:59:59");
        rule.setDuration(2);
        rule.setAlertSilentPeriod(0);
        rule.setUpdateTime(start.minusDays(1));
        sample.setProductKey("product");
        sample.setServiceId("env");
        sample.setFunctionId("temp");
        sample.setDeviceId(1L);
        sample.setBindingVersion(1);
        when(rules.list(null, null, null, 1)).thenReturn(List.of(rule));
        when(alerts.samples(any(), any())).thenReturn(List.of(sample));
        when(service.record(any(), any(), any())).thenReturn(true);
        Map<String, String> state = new HashMap<>();
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        when(ops.get(anyString())).thenAnswer(i -> state.get(i.getArgument(0)));
        doAnswer(i -> state.put(i.getArgument(0), i.getArgument(1)))
            .when(ops).set(anyString(), anyString(), any(Duration.class));
        when(redis.delete(anyString())).thenAnswer(i -> state.remove(i.getArgument(0)) != null);
    }

    @Test
    void duplicateMinuteAfterNotificationCannotStartAnotherStreak()
    {
        check(1, "56");
        check(2, "56");
        check(2, "56");
        check(3, "56");
        verify(service, times(1)).record(any(), any(), any());
    }

    @Test
    void resetsAfterNormalOrMissingDataAndSeparatesDevices()
    {
        check(1, "60");
        check(2, "30");
        check(3, "58");
        check(5, "59");
        sample.setDeviceId(2L);
        check(6, "57");
        verifyNoInteractions(service);
        check(7, "58");
        verify(service).record(rule, sample, start.plusMinutes(7));
    }

    @Test
    void appliesSilencePerRuleAndHonorsConfiguredDevice()
    {
        rule.setAlertSilentPeriod(5);
        rule.setDuration(1);
        rule.setIotId("wanted");
        sample.setIotId("other");
        check(0, "61");
        sample.setIotId("wanted");
        check(1, "62");
        check(3, "62");
        check(5, "62");
        verify(service, times(1)).record(any(), any(), any());
        check(6, "62");
        verify(service, times(2)).record(any(), any(), any());
    }

    private void check(int minute, String value)
    {
        sample.setAlarmTime(start.plusMinutes(minute));
        sample.setDataValue(value);
        engine.evaluate(start.plusMinutes(minute));
    }
}
