package com.zzyl.nursing.insights.metrics;

import com.zzyl.common.exception.ServiceException;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import static com.zzyl.nursing.insights.metrics.MetricsFixture.NOW;
import static org.junit.jupiter.api.Assertions.*;

class OperationsMetricsTest
{
    private JdbcTemplate db;
    private OperationsMetrics service;

    @BeforeEach
    void setup() throws Exception
    {
        var fixture = new MetricsFixture();
        service = new OperationsMetrics(fixture.mapper);
        db = fixture.db;
        db.execute("create table alert_data(create_time timestamp,claimed_at timestamp)");
        db.execute("create table reservation(visit_time timestamp,status int,cancel_time timestamp)");
        db.execute("create table care_order(create_time timestamp,status int,amount decimal(10,2))");
        db.execute("create table care_bill(create_time timestamp,confirmed_at timestamp,amount decimal(10,2))");
    }

    @Test
    void excludesVoidAndFutureTasksAndWeightsOnlyTimedResponses()
    {
        db.update("insert into care_task values (21,3,null,1,'2027-01-12 07:00','2027-01-12 07:03'),"
            + "(21,3,null,2,'2027-01-12 08:00','2027-01-12 08:07'),"
            + "(21,3,null,3,'2027-01-12 07:00',null),(22,3,null,0,'2027-01-11 08:00',null),"
            + "(22,3,null,0,'2027-01-12 12:00',null),(22,3,null,0,'2027-01-05 20:00',null)");
        db.update("insert into alert_data values ('2027-01-06','2027-01-06 00:00:30'),"
            + "('2027-01-11','2027-01-11 00:00:03'),('2027-01-11','2027-01-11 00:00:06'),"
            + "('2027-01-12 09:00','2027-01-12 08:00'),('2027-01-12 09:45','2027-01-12 10:02'),"
            + "('2027-01-12',null),('2027-01-12 12:00',null)");
        var report = service.report(new MetricWindow(7, NOW));
        assertEquals(3, report.getBeds().getTotal());
        assertEquals(2, report.getBeds().getOccupied());
        assertEquals(new BigDecimal("66.67"), report.getBeds().getOccupancyRate());
        assertEquals(1, report.getTotal().getAdmissions());
        assertEquals(3, report.getTotal().getDueTasks());
        assertEquals(1, report.getTotal().getCompletedTasks());
        assertEquals(1, report.getTotal().getAbnormalTasks());
        assertEquals(new BigDecimal("33.33"), report.getTotal().getCompletionRate());
        assertEquals(2, report.getCareDays());
        assertEquals(new BigDecimal("0.50"), report.getCompletedPerCareDay());
        assertEquals(6, report.getTotal().getAlerts());
        assertEquals(3, report.getTotal().getResponseCount());
        assertEquals(new BigDecimal("13.00"), report.getTotal().getAverageResponseSeconds());
        assertEquals(7, report.getDays().size());
        assertEquals(NOW.toLocalDate(), report.getDays().get(6).getDay());
        assertNull(report.getDays().get(6).getAverageResponseSeconds());
        assertEquals(4, service.report(new MetricWindow(30, NOW)).getTotal().getDueTasks());
    }

    @Test
    void visitsOrdersAndBillsHaveIndependentDatesAndAmounts()
    {
        db.update("insert into reservation values ('2027-01-12 09:30',0,null), ('2027-01-12 09:45',0,null),"
            + "('2027-01-12 09:00',1,null),('2027-01-12',2,'2027-01-11'),"
            + "(null,null,'2027-01-12'),('2027-01-12 10:30',0,null)");
        db.update("insert into care_order values ('2027-01-06',1,12.35),('2027-01-11',2,90.10),"
            + "('2027-01-12 10:00',0,21.73), ('2027-01-12 11:00',0,44.40)");
        db.update("insert into care_bill values ('2027-01-11','2027-01-12',12.35),('2027-01-11',null,0.01),"
            + "('2027-01-12','2027-01-12 10:30',1),('2027-01-14',null,100)");
        var report = service.report(new MetricWindow(7, NOW));
        var total = report.getTotal();
        assertEquals(4, total.getVisits());
        assertEquals(1, total.getCompletedVisits());
        assertEquals(1, total.getExpiredVisits());
        assertEquals(1, total.getCancelledVisits());
        assertEquals(3, total.getOrders());
        assertEquals(1, total.getCompletedOrders());
        assertEquals(1, total.getCancelledOrders());
        assertEquals(new BigDecimal("34.08"), total.getOrderAmount());
        assertEquals(3, total.getBills());
        assertEquals(1, total.getConfirmedBills());
        assertEquals(new BigDecimal("13.36"), total.getBilledAmount());
        assertEquals(new BigDecimal("12.35"), total.getConfirmedAmount());
        assertEquals(2, report.getBillDays());
        assertEquals(new BigDecimal("6.68"), report.getBilledPerBillDay());
        assertEquals(new BigDecimal("12.36"), report.getDays().get(5).getBilledAmount());
    }

    @Test
    void activeServicesCountTowardsOrderValueButStoppedServicesNeverBecomeBills()
    {
        db.update("insert into care_order values ('2027-01-11',3,14.28),('2027-01-12',4,60.01),"
            + "('2027-01-12',1,2.03),('2027-01-12',2,4.44)");
        var report = service.report(new MetricWindow(7, NOW));
        var total = report.getTotal();
        assertEquals(4, total.getOrders());
        assertEquals(new BigDecimal("16.31"), total.getOrderAmount());
        assertEquals(1, total.getInServiceOrders());
        assertEquals(1, total.getStoppedOrders());
        assertEquals(0, report.getDays().get(5).getStoppedOrders());
        assertEquals(0, report.getDays().get(6).getInServiceOrders());
        assertEquals(new BigDecimal("14.28"), report.getDays().get(5).getOrderAmount());
        assertEquals(new BigDecimal("2.03"), report.getDays().get(6).getOrderAmount());
        assertEquals(1, total.getCancelledOrders());
        assertEquals(1, total.getCompletedOrders());
        assertEquals(0, total.getBills());
    }

    @Test
    void emptyDenominatorsRemainUnknown()
    {
        db.update("delete from bed");
        var result = service.report(new MetricWindow(30, NOW));
        assertEquals(30, result.getDays().size());
        assertNull(result.getBeds().getOccupancyRate());
        assertNull(result.getCompletedPerCareDay());
        assertNull(result.getBilledPerBillDay());
        assertNull(result.getTotal().getAverageResponseSeconds());
        assertNull(result.getTotal().getCompletionRate());
        assertThrows(ServiceException.class, () -> service.report(new MetricWindow(365, NOW)));
    }
}
