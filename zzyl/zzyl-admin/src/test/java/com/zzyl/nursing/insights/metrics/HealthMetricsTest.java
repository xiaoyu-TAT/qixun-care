package com.zzyl.nursing.insights.metrics;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zzyl.common.exception.ServiceException;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import static com.zzyl.nursing.insights.metrics.MetricsFixture.NOW;
import static org.junit.jupiter.api.Assertions.*;

class HealthMetricsTest
{
    private JdbcTemplate db;
    private HealthMetrics service;

    @BeforeEach
    void setup() throws Exception
    {
        var fixture = new MetricsFixture();
        db = fixture.db;
        service = new HealthMetrics(fixture.mapper);
        db.execute("create table device(id bigint, bound_elder bigint, binding_version int, binding_time timestamp, product_name varchar)");
        db.execute("create table device_data(device_id bigint, binding_version int, binding_location bigint, "
            + "service_id varchar, function_id varchar, data_value varchar, alarm_time timestamp)");
        db.update("insert into device values(41,11,2,'2027-01-10 12:00','合成手表'),(42,11,2,'2027-01-11','合成床垫')");
    }

    @Test
    void activeDutyAndUnfinishedOwnerOnlyWithCurrentStayAndAccount()
    {
        assertTrue(service.residents(3L, false, NOW).isEmpty());
        assertEquals(2, service.residents(3L, true, NOW).size());
        var visible = service.residents(4L, false, NOW);
        assertEquals(1, visible.size());
        assertEquals(21L, visible.get(0).getCheckInId());
        assertEquals(3, new ObjectMapper().valueToTree(visible.get(0)).size());
        db.update("insert into care_task values(22,3,4,0,'2027-01-11',null)");
        assertEquals(22L, service.residents(3L, false, NOW).get(0).getCheckInId());
        assertEquals(403, assertThrows(ServiceException.class,
            () -> service.report(4L, false, 22L, new MetricWindow(7, NOW))).getCode());
        db.update("update care_task set status=1");
        assertTrue(service.residents(3L, false, NOW).isEmpty());
        db.update("update sys_user set status='1' where user_id=4");
        assertThrows(ServiceException.class, () -> service.report(4L, false, 21L, new MetricWindow(7, NOW)));
        db.update("update contract set status=2 where check_in_id=21");
        assertThrows(ServiceException.class, () -> service.report(3L, true, 21L, new MetricWindow(7, NOW)));
    }

    @Test
    void currentDutyAndPendingTaskCannotOutliveNursingEligibility()
    {
        db.update("insert into care_task values(22,3,null,0,'2027-01-11',null)");
        assertEquals(1, service.residents(4L, false, NOW).size());
        assertEquals(1, service.residents(3L, false, NOW).size());

        // 默认分工仍在，其他角色也有操作权限，但已经不再是护理员。
        db.update("delete from sys_user_role where user_id=4 and role_id=1");
        assertTrue(service.residents(4L, false, NOW).isEmpty());
        assertEquals(403, assertThrows(ServiceException.class,
            () -> service.report(4L, false, 21L, new MetricWindow(7, NOW))).getCode());

        // 仍有本人待办，但执行权限已被撤回。
        db.update("delete from sys_role_menu where role_id=1 and menu_id=2");
        assertTrue(service.residents(3L, false, NOW).isEmpty());
        assertEquals(403, assertThrows(ServiceException.class,
            () -> service.report(3L, false, 22L, new MetricWindow(7, NOW))).getCode());
        assertEquals(2, service.residents(3L, true, NOW).size());
    }

    @Test
    void sampleWeightedAverageKeepsMissingDaysSeparateFromZeroAndDoesNotInterpolate()
    {
        String sql = "insert into device_data values(?,?,?,'watch_services',?,?,?)";
        db.update(sql, 41, 2, 11, "HeartRate", "70", NOW.minusDays(2).plusHours(2));
        db.update(sql, 41, 2, 11, "HeartRate", "80", NOW.minusHours(1));
        db.update(sql, 41, 2, 11, "HeartRate", "84.6", NOW);
        db.update(sql, 41, 2, 11, "HeartRate", "100", NOW.plusSeconds(1));
        db.update(sql, 41, 2, 11, "HeartRate", "100", NOW.minusDays(2));
        db.update(sql, 41, 1, 11, "HeartRate", "100", NOW);
        db.update(sql, 41, 2, 12, "HeartRate", "100", NOW);
        db.update(sql, 42, 2, 11, "HeartRate", "100", NOW);
        db.update(sql, 41, 2, 11, "HeartRate", "未知", NOW);
        db.update(sql, 41, 2, 11, "xueyang", "0", NOW);
        var report = service.report(4L, false, 21L, new MetricWindow(7, NOW));
        assertEquals(3, report.getEligibleDays());
        var heart = report.getIndicators().get(0);
        assertEquals("HeartRate", heart.getKey());
        assertEquals(3, heart.getSamples());
        assertEquals(2, heart.getValidDays());
        assertEquals(1, heart.getMissingDays());
        assertEquals(new BigDecimal("78.20"), heart.getAverage());
        assertEquals(7, heart.getDays().size());
        assertNull(heart.getDays().get(5).getAverage());
        assertEquals(new BigDecimal("82.30"), heart.getDays().get(6).getAverage());
        assertEquals(new BigDecimal("0.00"), report.getIndicators().get(1).getAverage());
        assertNull(report.getIndicators().get(2).getAverage());
        db.update("update device set binding_version=3");
        assertEquals(0, service.report(4L, false, 21L, new MetricWindow(30, NOW)).getIndicators().get(0).getSamples());
    }

    @Test
    void noDeviceOrOutOfStayValuesNeverBecomeReadings()
    {
        var none = service.report(3L, true, 22L, new MetricWindow(30, NOW));
        assertFalse(none.isHasWatch());
        assertEquals(0, none.getEligibleDays());
        assertEquals(30, none.getIndicators().get(0).getDays().size());
        db.update("update device set binding_time='2026-01-01'");
        db.update("insert into device_data values(41,2,11,'watch_services','HeartRate','77','2027-01-09')");
        assertEquals(0, service.report(4L, false, 21L, new MetricWindow(7, NOW)).getIndicators().get(0).getSamples());
        assertThrows(ServiceException.class, () -> service.report(4L, false, 21L, new MetricWindow(14, NOW)));
        db.update("update elder set bed_id=3");
        assertTrue(service.residents(3L, true, NOW).isEmpty());
    }
}
