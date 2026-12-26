package com.zzyl.nursing.iot;

import com.zzyl.common.core.domain.model.LoginUser;
import com.zzyl.nursing.iot.mapper.AlertMapper;
import com.zzyl.nursing.iot.mapper.AlertRuleMapper;
import com.zzyl.nursing.task.IotAlertTask;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ReportTimeoutTest
{
    private final AlertRuleMapper rules = mock(AlertRuleMapper.class);
    private final AlertMapper alerts = mock(AlertMapper.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final AlertService service = new AlertService(rules, alerts, events);
    private final AlertEngine engine = new AlertEngine(rules, alerts, service);
    private final LocalDateTime now = LocalDateTime.of(2026, 3, 2, 0, 0, 5);
    private final Clock clock = Clock.fixed(now.atZone(IotTime.ZONE).toInstant(), IotTime.ZONE);

    @Test
    void scheduledTaskStillChecksForMissingReportsWithoutThresholdRules()
    {
        try (var context = new AnnotationConfigApplicationContext())
        {
            context.setEnvironment(new MockEnvironment());
            context.registerBean(AlertEngine.class, () -> engine);
            context.register(IotAlertTask.class);
            context.refresh();
            context.getBean(IotAlertTask.class).evaluate();
        }
        verify(rules).list(null, null, null, 1);
        verify(alerts).reportTimeouts(isNull(), any(), eq(15));
    }

    @Test
    void usesLockedDeviceSnapshotAndExistingEquipmentRecipients() throws Exception
    {
        AlertRecord candidate = device(7L);
        AlertRecord current = device(7L);
        current.setDeviceName("床位监测带");
        current.setReportCheckInId(27L);
        current.setAccessLocation("一楼,101,2");
        when(alerts.reportTimeouts(null, now, 7)).thenReturn(List.of(candidate));
        when(alerts.lockSource(candidate, 0)).thenReturn(new AlertMapper.Scope());
        when(alerts.reportTimeouts(7L, now, 7)).thenReturn(List.of(current));
        doAnswer(call -> { current.setId(42L); return null; }).when(alerts).insert(current);
        when(alerts.recipients(42L)).thenReturn(List.of(1L, 9L));
        engine.checkReports(clock, 7);
        var order = inOrder(alerts, events);
        order.verify(alerts).lockSource(candidate, 0);
        order.verify(alerts).reportTimeouts(7L, now, 7);
        order.verify(alerts).insert(current);
        order.verify(alerts).addRecipients(current);
        order.verify(events).publishEvent(argThat((AlertChange change) -> change.getNotifyType() == AlertChange.CREATED
            && change.getRecord() == current && change.getRecipients().equals(List.of(1L, 9L))));
        assertEquals(1, current.getType());
        assertEquals(0L, current.getElderId());
        assertEquals(0L, current.getAlertRuleId());
        assertEquals(now, current.getAlarmTime());
        assertEquals(now.withSecond(0), current.getPeriodAt());
        assertTrue(current.getAlertReason().contains("7 分钟"));
        assertFalse(current.getAlertReason().contains("离线"));
        assertEquals("无有效上报", current.getDataValue());
        verifyInbox(current);
    }

    private void verifyInbox(AlertRecord current) throws Exception
    {
        LoginUser login = new LoginUser();
        login.setUserId(9L);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(login, null));
        try
        {
            when(alerts.list(argThat(q -> Long.valueOf(42).equals(q.getId()) && Integer.valueOf(1).equals(q.getType())),
                eq(9L))).thenReturn(List.of(current));
            MockMvcBuilders.standaloneSetup(new AlertController(service)).build()
                .perform(get("/alert-data/pageQuery").param("id", "42").param("type", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.rows[0].alertRuleName").value("长时间未上报"))
                .andExpect(jsonPath("$.rows[0].functionId").value("ReportTimeout"))
                .andExpect(jsonPath("$.rows[0].alertRuleId").value(0))
                .andExpect(jsonPath("$.rows[0].reportCheckInId").doesNotExist())
                .andExpect(jsonPath("$.rows[0].accessLocation").value("一楼,101,2"));
        }
        finally
        {
            SecurityContextHolder.clearContext();
            com.github.pagehelper.PageHelper.clearPage();
        }
    }

    @Test
    void skipsUnboundOrRecoveredDevicesAndContinuesAfterAnIndividualFailure()
    {
        AlertRecord failed = device(1L);
        AlertRecord removed = device(2L);
        AlertRecord recovered = device(3L);
        when(alerts.reportTimeouts(null, now, 15)).thenReturn(List.of(failed, removed, recovered));
        when(alerts.lockSource(failed, 0)).thenThrow(new IllegalStateException());
        when(alerts.lockSource(recovered, 0)).thenReturn(new AlertMapper.Scope());
        engine.checkReports(clock, 15);
        verify(alerts, never()).reportTimeouts(2L, now, 15);
        verify(alerts).reportTimeouts(3L, now, 15);
        verify(alerts, never()).insert(any());
        verifyNoInteractions(events);
    }

    @Test
    void usesTheClockAfterWaitingForTheDeviceLock()
    {
        Clock advancing = mock(Clock.class);
        when(advancing.getZone()).thenReturn(IotTime.ZONE);
        when(advancing.instant()).thenReturn(clock.instant(), clock.instant().plusSeconds(3));
        AlertRecord candidate = device(7L);
        when(alerts.reportTimeouts(null, now, 15)).thenReturn(List.of(candidate));
        when(alerts.lockSource(candidate, 0)).thenReturn(new AlertMapper.Scope());
        engine.checkReports(advancing, 15);
        verify(alerts).reportTimeouts(7L, now.plusSeconds(3), 15);
        verifyNoInteractions(events);
    }

    @Test
    void disablingTimeoutsDoesNotTouchReadingsOrSendNotifications()
    {
        engine.checkReports(clock, 0);
        engine.checkReports(clock, -1);
        verifyNoInteractions(alerts, events);
    }

    private AlertRecord device(long id)
    {
        AlertRecord device = new AlertRecord();
        device.setDeviceId(id);
        device.setBindingVersion(1);
        device.setPhysicalLocationType(2);
        return device;
    }
}
