package com.zzyl.nursing.iot;

import com.zzyl.nursing.iot.mapper.AlertMapper;
import com.zzyl.nursing.iot.mapper.AlertRuleMapper;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AlertEngineTest
{
    private final AlertRuleMapper rules = mock(AlertRuleMapper.class);
    private final AlertMapper alerts = mock(AlertMapper.class);
    private final List<AlertRecord> samples = new ArrayList<>();
    private final List<AlertRecord> sent = new ArrayList<>();
    private final AlertService service = new AlertService(rules, alerts, event -> sent.add(((AlertChange) event).getRecord()));
    private final AlertEngine engine = new AlertEngine(rules, alerts, service);
    private final LocalDateTime start = LocalDateTime.of(2026, 3, 1, 23, 59);
    private final AlertRule rule = new AlertRule();
    private final AlertMapper.Scope scope = new AlertMapper.Scope();
    private final List<Long> queryMinutes = new ArrayList<>();
    private int bindingVersion = 1;

    @BeforeEach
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
        when(rules.list(null, null, null, 1)).thenReturn(List.of(rule));
        when(rules.lock(1L)).thenReturn(rule);
        scope.setSince(start.minusDays(1));
        when(alerts.lockSource(any(), anyInt())).thenAnswer(i -> {
            AlertRecord source = i.getArgument(0);
            return source.getBindingVersion() == bindingVersion ? scope : null;
        });
        when(alerts.sources(any(), any())).thenAnswer(i -> sources(i.getArgument(0), i.getArgument(1)));
        when(alerts.minutes(any(), any(), any())).thenAnswer(i -> minutes(i.getArgument(0), i.getArgument(1), i.getArgument(2)));
        when(alerts.overlaps(any(), any(), any(), any())).thenAnswer(i -> {
            AlertRecord source = i.getArgument(0);
            return sent.stream().anyMatch(r -> r.getDeviceId().equals(source.getDeviceId())
                && r.getElderId().equals(source.getElderId()) && r.getRevision().equals(source.getRevision())
                && r.getBindingVersion().equals(source.getBindingVersion())
                && !r.getPeriodAt().isBefore(i.getArgument(1)) && r.getPeriodAt().isBefore(i.getArgument(2))
                && (r.getPeriodAt().equals(source.getPeriodAt()) || !r.getAlarmTime().isBefore(i.getArgument(3))));
        });
    }

    @Test
    void lateReportIsEvaluatedAtItsOwnMinuteAfterMidnight()
    {
        rule.setDuration(1);
        scan(0);
        AlertRecord late = add(0, "60");
        scan(1);
        scan(2);
        assertEquals(1, sent.size());
        assertEquals(start, sent.get(0).getPeriodAt());
        assertEquals(late.getAlarmTime(), sent.get(0).getAlarmTime());
    }

    @Test
    void finalPassUsesLatestAbnormalSnapshot() throws Exception
    {
        correctBeforeLock("60", "71");
        assertEquals(1, sent.size());
        assertEquals(start, sent.get(0).getPeriodAt());
        assertEquals(start.plusSeconds(50), sent.get(0).getAlarmTime());
        assertEquals("71", sent.get(0).getDataValue());
        assertEquals("更正后的设备名", sent.get(0).getDeviceName());
    }

    @Test
    void finalPassRechecksInitiallyNormalReading() throws Exception
    {
        correctBeforeLock("13", "72");
        assertEquals(1, sent.size());
        assertEquals("72", sent.get(0).getDataValue());
    }

    @Test
    void finalPassRejectsReadingCorrectedToNormal() throws Exception
    {
        correctBeforeLock("60", "12");
        assertTrue(sent.isEmpty());
    }

    private void correctBeforeLock(String first, String last) throws Exception
    {
        rule.setDuration(1);
        AlertRecord candidate = add(0, first);
        CountDownLatch selected = new CountDownLatch(1);
        CountDownLatch committed = new CountDownLatch(1);
        doAnswer(i -> {
            selected.countDown();
            assertTrue(committed.await(5, TimeUnit.SECONDS));
            return List.of(candidate);
        }).when(alerts).sources(start, start.plusMinutes(5));
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try
        {
            Future<?> finalPass = executor.submit(() -> scan(4));
            assertTrue(selected.await(5, TimeUnit.SECONDS));
            AlertRecord corrected = add(0, last);
            corrected.setAlarmTime(start.plusSeconds(50));
            corrected.setDeviceName("更正后的设备名");
            committed.countDown();
            finalPass.get(5, TimeUnit.SECONDS);
            scan(5);
        }
        finally
        {
            committed.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    @Test
    void includesOnlyFiveClosedMinutesAndKeepsNewerEvents()
    {
        rule.setDuration(1);
        add(-5, "68");
        add(0, "56");
        add(1, "61");
        add(2, "63");
        scan(0);
        add(-4, "59");
        scan(0);
        scan(0);
        assertEquals(List.of(start, start.minusMinutes(4)), periods());
    }

    @Test
    void fillingGapDoesNotReuseMinutesAfterNotification()
    {
        add(0, "56");
        add(2, "56");
        scan(2);
        assertTrue(sent.isEmpty());
        add(1, "58");
        scan(2);
        scan(2);
        add(3, "59");
        scan(3);
        assertEquals(List.of(start.plusMinutes(1), start.plusMinutes(3)), periods());
    }

    @Test
    void correctedMinuteBreaksStreakAndOtherDeviceCannotFillIt()
    {
        AlertRecord first = add(0, "60");
        scan(0);
        first.setAlarmTime(start.plusSeconds(59));
        first.setDataValue("30");
        add(1, "58");
        add(2, "56").setDeviceId(2L);
        scan(2);
        assertTrue(sent.isEmpty());
        add(3, "56").setDeviceId(2L);
        scan(3);
        assertEquals(List.of(start.plusMinutes(3)), periods());
        assertEquals(2L, sent.get(0).getDeviceId());
    }

    @Test
    void silenceProtectsBothSidesOfAPreviouslySentMinuteAndHonorsConfiguredDevice()
    {
        rule.setAlertSilentPeriod(3);
        rule.setDuration(1);
        rule.setIotId("wanted");
        AlertRecord other = add(0, "61");
        other.setIotId("other");
        other.setDeviceId(2L);
        add(2, "62");
        scan(2);
        add(1, "63");
        add(4, "64");
        scan(4);
        add(5, "65");
        scan(5);
        assertEquals(List.of(start.plusMinutes(2), start.plusMinutes(5)), periods());
    }

    @Test
    void longDurationUsesEarlierContextButCannotCrossBindingOrRuleChanges()
    {
        rule.setDuration(7);
        for (int n = -6; n <= 0; n++) add(n, "60");
        scope.setSince(start.minusMinutes(5));
        scan(0);
        assertTrue(sent.isEmpty());
        scope.setSince(start.minusDays(1));
        rule.setUpdateTime(start.minusMinutes(6).plusSeconds(45));
        scan(0);
        assertTrue(sent.isEmpty());
        add(1, "60");
        scan(1);
        assertEquals(List.of(start.plusMinutes(1)), periods());
    }

    @Test
    void readmissionRejectsEarlierSamplesAndStartsItsOwnSilencePeriod()
    {
        rule.setDuration(1);
        rule.setAlertDataType(0);
        rule.setAlertSilentPeriod(5);
        scope.setElderId(4L);
        add(0, "60");
        scan(0);
        scope.setSince(start.plusMinutes(2));
        add(1, "61");
        add(2, "62");
        add(3, "63");
        scan(3);
        assertEquals(List.of(start, start.plusMinutes(2)), periods());
    }

    @Test
    void sameMinuteReadmissionKeepsUniqueEventButDoesNotSilenceNextMinute()
    {
        rule.setDuration(1);
        rule.setAlertDataType(0);
        rule.setAlertSilentPeriod(5);
        scope.setElderId(4L);
        add(0, "60");
        scan(0);
        scope.setSince(start.plusSeconds(35));
        add(0, "61").setAlarmTime(start.plusSeconds(50));
        add(1, "62");
        scan(1);
        assertEquals(List.of(start, start.plusMinutes(1)), periods());
        assertEquals("60", sent.get(0).getDataValue());
    }

    @Test
    void movingDeviceToAnotherBedRejectsOldVersionAndRestartsStreak()
    {
        rule.setAlertDataType(0);
        scope.setElderId(4L);
        AlertRecord old = add(0, "60");
        scan(0);
        bindingVersion++;
        scope.setElderId(7L);
        scope.setSince(start.plusMinutes(1));
        service.evaluate(rule, old, start, start.plusMinutes(1));
        add(1, "61");
        scan(1);
        assertTrue(sent.isEmpty());
        add(2, "62");
        scan(2);
        assertEquals(List.of(start.plusMinutes(2)), periods());
        assertEquals(7L, sent.get(0).getElderId());
        assertEquals(2, sent.get(0).getBindingVersion());
    }

    @Test
    void verifiesLongRulesInBoundedBatchesAndStopsAtGap()
    {
        rule.setDuration(122);
        for (int n = -121; n <= 0; n++) if (n != -61) add(n, "60");
        scan(4);
        assertTrue(sent.isEmpty());
        assertEquals(List.of(5L, 60L, 60L), queryMinutes);
        queryMinutes.clear();
        add(-61, "71");
        scan(4);
        assertEquals(List.of(5L, 60L, 60L, 1L), queryMinutes);
        assertEquals(List.of(start), periods());
    }

    @Test
    void impossibleDurationDoesNotReadUnboundedHistory()
    {
        rule.setDuration(Integer.MAX_VALUE);
        add(0, "60");
        scan(4);
        assertEquals(List.of(5L), queryMinutes);
        assertTrue(sent.isEmpty());
    }

    @Test
    void rechecksRuleAndResidentWhileLocked()
    {
        rule.setAlertDataType(0);
        rule.setDuration(1);
        add(0, "60");
        AlertRule changed = new AlertRule();
        changed.setRevision(2);
        when(rules.lock(1L)).thenReturn(changed, rule);
        scan(1);
        verify(alerts, never()).lockSource(any(), anyInt());
        scan(2);
        verify(alerts, never()).insert(any());
        assertTrue(sent.isEmpty());
    }

    private void scan(int minute)
    {
        engine.evaluate(start.plusMinutes(minute));
    }

    private AlertRecord add(int minute, String value)
    {
        AlertRecord sample = new AlertRecord();
        sample.setProductKey("product");
        sample.setIotId("wanted");
        sample.setServiceId("env");
        sample.setFunctionId("temp");
        sample.setDeviceId(1L);
        sample.setPhysicalLocationType(2);
        sample.setBindingVersion(bindingVersion);
        sample.setAlarmTime(start.plusMinutes(minute).plusSeconds(10));
        sample.setDataValue(value);
        samples.add(sample);
        return sample;
    }

    private List<AlertRecord> sources(LocalDateTime from, LocalDateTime end)
    {
        Map<List<?>, AlertRecord> result = new LinkedHashMap<>();
        for (AlertRecord s : samples)
        {
            if (s.getBindingVersion() != bindingVersion || s.getAlarmTime().isBefore(from) || !s.getAlarmTime().isBefore(end)) continue;
            result.put(List.of(s.getDeviceId(), s.getServiceId(), s.getFunctionId()), s);
        }
        return new ArrayList<>(result.values());
    }

    private List<AlertRecord> minutes(AlertRecord source, LocalDateTime from, LocalDateTime end)
    {
        queryMinutes.add(ChronoUnit.MINUTES.between(from, end));
        Map<LocalDateTime, AlertRecord> latest = new LinkedHashMap<>();
        samples.stream().filter(s -> s.getDeviceId().equals(source.getDeviceId())
                && s.getBindingVersion().equals(source.getBindingVersion())
                && s.getServiceId().equals(source.getServiceId()) && s.getFunctionId().equals(source.getFunctionId()))
            .filter(s -> !s.getAlarmTime().isBefore(from) && s.getAlarmTime().isBefore(end))
            .sorted(Comparator.comparing(AlertRecord::getAlarmTime))
            .forEach(s -> latest.put(s.getAlarmTime().truncatedTo(ChronoUnit.MINUTES), s));
        return new ArrayList<>(latest.values());
    }

    private List<LocalDateTime> periods()
    {
        return sent.stream().map(AlertRecord::getPeriodAt).collect(Collectors.toList());
    }

    @Test
    void offlineExampleRuleCannotMonitorRealBandsEvenWhenEnabledInStorage()
    {
        rule.setDuration(1);
        rule.setProductKey("qx-demo-band");
        rule.setCreateBy("qx.demo.v1");
        AlertRecord source = add(0, "80");
        source.setProductKey(rule.getProductKey());
        scan(0);
        assertTrue(sent.isEmpty());
        verify(alerts, never()).sources(any(), any());

        rule.setCreateBy("staff");
        scan(1);
        assertEquals(1, sent.size());
    }
}
