package com.zzyl.nursing;

import com.zzyl.nursing.iot.AlertRecord;
import com.zzyl.nursing.iot.mapper.AlertMapper;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import static org.junit.jupiter.api.Assertions.*;

/** 用实际报警映射校验上报窗口和恢复条件，无需连接外部服务。 */
class ReportTimeoutPersistenceTest
{
    private final LocalDateTime midnight = LocalDateTime.of(2026, 3, 2, 0, 0);
    private final SingleConnectionDataSource source = new SingleConnectionDataSource("jdbc:h2:mem:;MODE=MySQL", true);
    private AlertMapper alerts;
    private JdbcTemplate db;

    @BeforeEach
    void bindOccupiedBed() throws Exception
    {
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(source);
        factory.setMapperLocations(new ClassPathResource("mapper/nursing/AlertMapper.xml"));
        alerts = new SqlSessionTemplate(factory.getObject()).getMapper(AlertMapper.class);
        db = new JdbcTemplate(source);
        db.execute("create table device(id bigint, binding_version int, physical_location_type int, product_name varchar, "
            + "bound_bed bigint, bound_elder bigint, binding_time timestamp, product_key varchar, iot_id varchar, managed int)");
        db.execute("create table elder(id bigint, bed_id bigint, status int)");
        db.execute("create table bed(id bigint, bed_status int)");
        db.execute("create table stay_change(check_in_id bigint, action_type varchar, changed_at timestamp)");
        db.execute("create table check_in(bed_id bigint, elder_id bigint, status int, start_date timestamp, "
            + "create_time timestamp, end_date timestamp, id bigint)");
        db.execute("create table device_data(device_id bigint, binding_version int, service_id varchar, "
            + "function_id varchar, data_value varchar, alarm_time timestamp, create_time timestamp, create_time_precision int)");
        db.execute("create table alert_data(id bigint, alert_rule_id bigint, revision int, device_id bigint, "
            + "binding_version int, elder_id bigint, period_at timestamp, alarm_time timestamp, report_check_in_id bigint)");
        db.update("insert into elder values (7, 3, 1)");
        db.update("insert into bed values (3, 1)");
        db.update("insert into check_in values (3, 7, 0, ?, ?, ?, 11)", midnight.minusDays(2), midnight.minusDays(1), midnight.plusDays(3));
        db.update("insert into device values (1, 2, 2, '睡眠监测带', 3, null, ?, 'band', 'band01', 0)", midnight.minusMinutes(15));
    }

    @AfterEach
    void closeDatabase()
    {
        source.destroy();
    }

    private List<AlertRecord> due(LocalDateTime at)
    {
        return alerts.reportTimeouts(null, at, 15);
    }

    private void report(String property, String value, LocalDateTime at, LocalDateTime received)
    {
        db.update("insert into device_data values (1, 2, 'sleep_services', ?, ?, ?, ?, 3)", property, value, at, received);
    }

    private void notified()
    {
        db.update("insert into alert_data values (1, 0, 1, 1, 2, 0, ?, ?, 11)", midnight, midnight);
    }

    @Test
    void firstBindingAndAnyCurrentMetricGiveTheWholeDeviceItsGracePeriod()
    {
        db.update("insert into device values (2, 1, 2, '烟雾报警器', 3, null, ?, 'band', 'band01', 0)", midnight.minusDays(1));
        db.update("insert into device_data values (1, 1, 'sleep_services', 'HeartRate', '72', ?, ?, 3)", midnight, midnight);
        assertTrue(due(midnight.minusNanos(1_000_000)).isEmpty());
        List<AlertRecord> missing = due(midnight);
        assertEquals(1, missing.size());
        assertEquals(1L, missing.get(0).getDeviceId());
        report("HeartRate", "72", midnight, midnight);
        LocalDateTime later = midnight.plusMinutes(8).plusNanos(123_000_000);
        report("BedExitCount", "0", later, later);
        assertTrue(due(later.plusMinutes(15).minusNanos(1_000_000)).isEmpty());
        assertEquals(1, due(later.plusMinutes(15)).size());
    }

    @Test
    void onlyTimelyValidReportsRearmTheNextOutageEvenIfAScanWasMissed()
    {
        notified();
        report("HeartRate", "", midnight.plusMinutes(1), midnight.plusMinutes(1));
        report("Unknown", "62", midnight.plusMinutes(2), midnight.plusMinutes(2));
        report("RespiratoryRate", "16", midnight.plusMinutes(3), midnight.plusMinutes(18));
        report("HeartRate", "70", midnight.plusHours(2), midnight.plusMinutes(4));
        assertTrue(due(midnight.plusHours(3)).isEmpty());
        report("RespiratoryRate", "17", midnight.plusHours(4), midnight.plusHours(4));
        assertEquals(1, due(midnight.plusHours(5)).size());
    }

    @Test
    void invalidBedTimesCannotStartANewIncident()
    {
        notified();
        report("BedTime", "20260230T203000Z", midnight.plusMinutes(1), midnight.plusMinutes(1));
        report("BedTime", "20260301T256000Z", midnight.plusMinutes(2), midnight.plusMinutes(2));
        assertTrue(due(midnight.plusHours(1)).isEmpty());
        report("BedTime", "20260301T173000Z", midnight.plusHours(2), midnight.plusHours(2));
        assertEquals(1, due(midnight.plusHours(3)).size());
    }

    @Test
    void legacyReceiptWithSecondPrecisionProtectsTheFirstScanUntilTheActualExpiry()
    {
        LocalDateTime event = midnight.plusNanos(777_000_000);
        db.update("insert into device_data values (1, 2, 'sleep_services', 'HeartRate', '76', ?, ?, 0)", event, midnight);
        assertTrue(due(midnight.plusSeconds(1)).isEmpty());
        assertTrue(due(event.plusMinutes(15).minusNanos(1_000_000)).isEmpty());
        assertEquals(1, due(event.plusMinutes(15)).size());
    }

    @Test
    void secondPrecisionNeverExtendsToAnotherSecondOrToNewExactSecondReceipts()
    {
        db.update("insert into device_data values (1, 2, 'sleep_services', 'HeartRate', '76', ?, ?, 0)",
            midnight.plusSeconds(1), midnight);
        report("RespiratoryRate", "16", midnight.plusNanos(777_000_000), midnight);
        assertEquals(1, due(midnight.plusSeconds(2)).size());
    }

    @Test
    void aFutureReadingCannotBecomeARecoveryWhenTheClockCatchesUp()
    {
        notified();
        LocalDateTime received = midnight.plusMinutes(2).plusNanos(100_000_000);
        report("HeartRate", "87", received.plusNanos(501_000_000), received);
        assertTrue(due(received.plusMinutes(16)).isEmpty());
    }

    @Test
    void recoveryDependsOnTheExactAgeAtReception()
    {
        notified();
        LocalDateTime at = midnight.plusMinutes(1).plusNanos(123_000_000);
        report("HeartRate", "70", at, at.plusMinutes(15));
        assertTrue(due(at.plusMinutes(16)).isEmpty());
        LocalDateTime next = at.plusMinutes(20);
        report("RespiratoryRate", "16", next, next.plusMinutes(15).minusNanos(1_000_000));
        assertEquals(1, due(next.plusMinutes(15)).size());
    }

    @Test
    void readmissionInTheSameSecondDoesNotInheritThePreviousTimeout()
    {
        notified();
        db.update("update check_in set status=1");
        db.update("insert into check_in values (3, 7, 0, ?, ?, ?, 12)", midnight.minusDays(1), midnight, midnight.plusDays(1));
        assertTrue(due(midnight.plusMinutes(14)).isEmpty());
        assertEquals(1, due(midnight.plusMinutes(15)).size());
    }

    @Test
    void watchMustMatchCurrentAdmissionAndTheNewStayGetsAFreshGracePeriod()
    {
        db.update("update device set product_name='智能手表', physical_location_type=-1, bound_bed=null, bound_elder=7");
        notified();
        db.update("update check_in set id=12, create_time=?", midnight.plusSeconds(10));
        assertTrue(due(midnight.plusMinutes(15)).isEmpty());
        assertEquals(1, due(midnight.plusMinutes(16)).size());
        db.update("insert into device_data values (1, 2, 'watch_services', 'BatteryPercentage', '0', ?, ?, 3)",
            midnight.plusMinutes(16), midnight.plusMinutes(16));
        assertTrue(due(midnight.plusMinutes(17)).isEmpty());
        db.update("update check_in set status=1");
        assertTrue(due(midnight.plusHours(1)).isEmpty());
    }

    @Test
    void bedBoundMeasurementsAndTimeoutsStartAtTheLatestMove()
    {
        LocalDateTime moved = midnight.plusMinutes(1);
        db.update("insert into stay_change values(11,'MOVE',?),(11,'MOVE',?),(11,'RENEW',?),(12,'MOVE',?)",
            midnight.minusHours(1), moved, moved.plusSeconds(5), moved.plusMinutes(2));
        // 上一位长者的读数晚到，依旧能进入五分钟补判的候选列表。
        report("HeartRate", "120", midnight.plusSeconds(40), moved.plusSeconds(10));
        AlertRecord candidate = alerts.sources(midnight, moved.plusMinutes(1)).get(0);
        assertEquals(moved, alerts.lockSource(candidate, 0).getSince());
        assertTrue(due(moved.plusMinutes(15).minusSeconds(1)).isEmpty());
        assertEquals(1, due(moved.plusMinutes(15)).size());
    }

    @Test
    void movingBedsDoesNotRestartTheWearableOrInheritAnOldBedTimeout()
    {
        notified();
        db.update("insert into stay_change values(11,'MOVE',?)", midnight.plusMinutes(1));
        assertEquals(1, due(midnight.plusMinutes(16)).size());
        db.update("update device set product_name='智能手表', physical_location_type=-1, bound_bed=null, bound_elder=7");
        db.update("delete from alert_data");
        assertEquals(1, due(midnight.plusMinutes(1)).size());
        AlertRecord watch = new AlertRecord();
        watch.setDeviceId(1L);
        watch.setBindingVersion(2);
        watch.setPhysicalLocationType(-1);
        assertEquals(midnight.minusMinutes(15), alerts.lockSource(watch, 0).getSince());
    }

    @Test
    void offlineBandsCannotStartTimeoutsOrThresholdAlarms()
    {
        db.update("update device set product_name='模拟智能手表', physical_location_type=-1, bound_bed=null, "
            + "bound_elder=7, product_key='qx-demo-band', iot_id='qx.demo.v1.band0'");
        db.update("insert into device_data values (1, 2, 'watch_services', 'HeartRate', '110', ?, ?, 3)",
            midnight, midnight);
        AlertRecord candidate = new AlertRecord();
        candidate.setDeviceId(1L);
        candidate.setBindingVersion(2);
        candidate.setPhysicalLocationType(-1);
        assertAll(
            () -> assertTrue(due(midnight.plusHours(1)).isEmpty()),
            () -> assertTrue(alerts.sources(midnight, midnight.plusMinutes(1)).isEmpty()),
            () -> assertNull(alerts.lockSource(candidate, 0))
        );
    }

    @Test
    void similarIdsAndManagedDevicesStillFeedBothChecks()
    {
        db.update("update device set product_name='智能手表', physical_location_type=-1, bound_bed=null, bound_elder=7");
        db.update("insert into device_data values (1, 2, 'watch_services', 'HeartRate', '110', ?, ?, 3)",
            midnight, midnight);
        for (String fields : List.of(
            "product_key='qx-demo-band', iot_id='qx.demo.v1.band42x'",
            "product_key='qx-demo-band', iot_id='qx.demo.v1.band42\n'",
            "product_key='qx-demo-band', iot_id='qx.demo.v2.band42'",
            "product_key='qx-demo-band', iot_id='QX.demo.v1.band42'",
            "product_key='qx-demo-band2', iot_id='qx.demo.v1.band42'",
            "product_key='QX-demo-band', iot_id='qx.demo.v1.band42'",
            "product_key='qx-demo-band', iot_id='qx.demo.v1.band42', managed=1"))
        {
            db.update("update device set " + fields);
            assertEquals(1, due(midnight.plusHours(1)).size());
            var candidates = alerts.sources(midnight, midnight.plusMinutes(1));
            assertEquals(1, candidates.size());
            assertNotNull(alerts.lockSource(candidates.get(0), 0));
        }
    }
}
