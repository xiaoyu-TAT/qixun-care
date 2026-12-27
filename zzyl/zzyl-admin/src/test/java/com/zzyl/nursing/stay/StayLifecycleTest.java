package com.zzyl.nursing.stay;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.care.mapper.CareTaskMapper;
import com.zzyl.nursing.dto.AbstractStayChange;
import com.zzyl.nursing.domain.CheckIn;
import com.zzyl.nursing.mapper.CheckInMapper;
import com.zzyl.nursing.service.impl.CheckInServiceImpl;
import com.zzyl.nursing.iot.DeviceData;
import com.zzyl.nursing.iot.LatestReadings;
import com.zzyl.nursing.iot.SensorView;
import com.zzyl.nursing.iot.SmartBedService;
import com.zzyl.nursing.iot.mapper.SmartBedMapper;
import com.zzyl.nursing.mapper.FacilityMapper;
import com.zzyl.nursing.mapper.StayLifecycleMapper;
import com.zzyl.nursing.service.ContractNumberGenerator;
import com.zzyl.nursing.service.StayLifecycleService;
import com.zzyl.nursing.vo.StayTimeline;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StayLifecycleTest extends StayFixture
{
    private StayLifecycleService service;
    private static final String OPERATOR = "合成员工";

    @BeforeEach
    void records() throws Exception
    {
        historySchema();
        service = new StayLifecycleService(sql.getMapper(StayLifecycleMapper.class), stays,
            sql.getMapper(FacilityMapper.class), new ContractNumberGenerator(), sql.getMapper(CareTaskMapper.class));
        db.execute("alter table contract add (contract_name varchar default '首签', contract_number varchar default 'HT0',"
            + "sign_date timestamp, agreement_path varchar default '原协议', termination_date date, termination_submitter varchar)");
        db.execute("create table check_in_config(check_in_id bigint, bed_fee decimal(10,2), fee_end_date timestamp,"
            + "update_by varchar,update_time timestamp)");
        db.update("insert into check_in_config values(100,100,?,null,null)", now.plusDays(5));
        db.execute("alter table bed add sort int");
        db.execute("create table floor(id bigint, name varchar, code int)");
        db.execute("create table room(id bigint, floor_id bigint,room_type_id bigint, code varchar, sort int)");
        db.execute("create table room_type(id bigint, name varchar, status int, price decimal(10,2), bed_count int)");
        db.update("insert into floor values(1,'合成楼层',1)");
        db.update("insert into room values(1,1,1,'甲',1),(2,1,2,'乙',2)");
        db.update("insert into room_type values(1,'甲',1,100,1),(2,'乙',1,200,2)");
        for (String statement : migration("31-care-tasks").split(";"))
            if (!statement.isBlank()) db.execute(statement);
        db.execute("create table care_order(id bigint primary key,check_in_id bigint,status int,project_name varchar,service_time timestamp)");
        db.execute("create table alert_data(id bigint primary key,report_check_in_id bigint,elder_id bigint,"
            + "type int,status int,alarm_time timestamp)");
    }

    @Test
    void renewalArchivesOriginalAndIsolatedFromStaleOrTerminatedRequests() throws Exception
    {
        var form = new AbstractStayChange.Renew();
        form.setVersion(0);
        form.setContractName("续签甲");
        form.setSignDate(now.minusDays(1));
        form.setAgreementPath("新协议");
        form.setEndDate(now.plusDays(3));
        assertThrows(ServiceException.class, () -> tx.execute(t -> service.renew(100L, form, OPERATOR)));
        form.setEndDate(now.plusDays(45));
        tx.execute(t -> service.renew(100L, form, OPERATOR));
        var summary = service.timeline(100L);
        assertEquals(1, summary.getVersion());
        assertEquals(form.getEndDate(), summary.getEndDate());
        assertEquals(form.getEndDate(), summary.getFeeEndDate());
        assertEquals(form.getEndDate(), summary.getStayUntil());
        assertEquals("HT0", summary.getChanges().get(0).getOldContractNumber());
        assertEquals(summary.getContractNumber(), summary.getChanges().get(0).getNewContractNumber());
        assertEquals("原协议", db.queryForObject("select old_agreement_path from stay_change", String.class));
        String payload = new ObjectMapper().findAndRegisterModules().writeValueAsString(summary);
        assertFalse(payload.contains("协议") || payload.contains("合成电话") || payload.contains("elderId"));
        assertThrows(ServiceException.class, () -> tx.execute(t -> service.renew(100L, form, OPERATOR)));
        form.setVersion(1);
        form.setEndDate(now.plusDays(60));
        db.update("update contract set status=3");
        assertThrows(ServiceException.class, () -> tx.execute(t -> service.renew(100L, form, OPERATOR)));
        assertEquals(1, service.timeline(100L).getVersion());
    }

    @Test
    void smartBedsAndOccupiedTreeShowOnlyCurrentResidentsAndRespectMoveTime()
    {
        var beds = sql.getMapper(SmartBedMapper.class);
        var facility = sql.getMapper(FacilityMapper.class);
        db.update("update check_in set start_date=?", now.plusHours(1));
        assertTrue(facility.bedTree(1).isEmpty());
        assertEquals(2, facility.bedTree(0).get(0).getChildren().get(0).getChildren().size());
        var reserved = beds.rooms(1L).get(0).getBedVoList().get(0);
        assertNull(reserved.getElderId());
        assertEquals(1, reserved.getBedStatus());
        db.update("update check_in set start_date=?", now.minusDays(2));
        assertFalse(facility.bedTree(1).isEmpty());
        assertEquals(now.minusDays(1), beds.rooms(1L).get(0).getBedVoList().get(0).getCheckInTime());
        tx.execute(t -> service.move(100L, move(7,200), OPERATOR));
        var moved = beds.rooms(1L).get(1).getBedVoList().get(0);
        assertEquals(3L, moved.getElderId());
        assertEquals(now.minusDays(1), moved.getCheckInTime());
        assertEquals(service.timeline(100L).getChanges().get(0).getChangedAt(), moved.readingsFrom(false));
    }

    @Test
    void afterMovingOnlyTheWearableKeepsReadingsFromThePreviousBed()
    {
        tx.execute(t -> service.move(100L, move(7, 200), OPERATOR));
        var source = mock(SmartBedMapper.class);
        when(source.rooms(1L)).thenReturn(sql.getMapper(SmartBedMapper.class).rooms(1L));
        var fixed = new SensorView();
        fixed.setPhysicalLocationType(2);
        fixed.setBindingLocation(7L);
        var wearable = new SensorView();
        wearable.setPhysicalLocationType(-1);
        wearable.setBindingLocation(3L);
        var previous = new DeviceData();
        previous.setAlarmTime(now.minusMinutes(2));
        var old = new DeviceData();
        old.setAlarmTime(now.minusDays(3));
        var current = new DeviceData();
        current.setAlarmTime(service.timeline(100L).getChanges().get(0).getChangedAt());
        fixed.setDeviceDataVos(List.of(old, previous, current));
        wearable.setDeviceDataVos(List.of(old, previous, current));
        when(source.sensors(1L)).thenReturn(List.of(fixed, wearable));
        new SmartBedService(source, mock(LatestReadings.class)).rooms(1L);
        assertEquals(List.of(current), fixed.getDeviceDataVos());
        assertEquals(List.of(previous, current), wearable.getDeviceDataVos());
    }

    @Test
    void aReservedBedDoesNotShowOldSensorReadings()
    {
        var source = mock(SmartBedMapper.class);
        db.update("update contract set status=3");
        when(source.rooms(1L)).thenReturn(sql.getMapper(SmartBedMapper.class).rooms(1L));
        var fixed = new SensorView();
        fixed.setPhysicalLocationType(2);
        fixed.setBindingLocation(6L);
        var reading = new DeviceData();
        reading.setAlarmTime(now.minusHours(2));
        fixed.setDeviceDataVos(List.of(reading));
        when(source.sensors(1L)).thenReturn(List.of(fixed));
        new SmartBedService(source, mock(LatestReadings.class)).rooms(1L);
        assertTrue(fixed.getDeviceDataVos().isEmpty());
    }

    @Test
    void renewalAfterExpiryDoesNotBackfillTheGap()
    {
        db.update("update contract set end_date=?,status=2", now.minusHours(12));
        db.update("update check_in set end_date=?", now.minusHours(12));
        assertEquals("EXPIRED", service.timeline(100L).getStayState());
        assertNull(health.scope(1L, "watch"));
        assertThrows(ServiceException.class, () -> tx.execute(t -> service.move(100L,move(7,200),OPERATOR)));
        var form = renewal();
        tx.execute(t -> service.renew(100L, form, OPERATOR));
        var renewed = service.timeline(100L);
        assertEquals(renewed.getChanges().get(0).getChangedAt(), renewed.getStartDate());
        assertEquals(renewed.getStartDate(), sql.getMapper(CareTaskMapper.class)
            .activeStay(100L, renewed.getStartDate()).getEffectiveFrom());
        assertEquals(renewed.getStartDate(), health.scope(1L, "watch").getSince());
    }

    private AbstractStayChange.Renew renewal()
    {
        var form = new AbstractStayChange.Renew();
        form.setVersion(0);
        form.setContractName("补签");
        form.setSignDate(now.minusDays(1));
        form.setAgreementPath("新协议");
        form.setEndDate(now.plusDays(45));
        return form;
    }

    private void careBeforeRenewal()
    {
        var time = now.minusHours(16);
        db.update("insert into care_task(id,check_in_id,elder_id,plan_id,plan_name,project_id,project_name,"
            + "scheduled_at,due_at,shift_no,status,assignee_id,pending_to_id,version) values"
            + "(5,100,3,1,'合成计划',2,'待交班',?,?,1,0,8,9,2),"
            + "(6,100,3,1,'合成计划',3,'已完成',?,?,1,1,9,null,3),"
            + "(7,100,3,1,'合成计划',4,'待执行',?,?,1,0,8,null,0)", time,time,time,time,time,time);
        db.update("update care_task set executed_at=?,executor_id=9,note='合成记录' where id=6", time);
        db.update("insert into care_transfer(task_id,kind,from_user_id,to_user_id,operator_id,created_at,confirmed_at)"
            + " values(5,1,8,9,8,?,null),(6,1,8,9,8,?,?)", time,time,time);
    }

    @Test
    void expiredRenewalStartsWithinTheDatabaseProcessingWindow()
    {
        db.update("update contract set end_date=?,status=2", now.minusHours(1));
        // 合同按秒记录，生效时间既不能回填空档，也不能晚于事务提交后的数据库时间。
        var before = db.queryForObject("select now()", LocalDateTime.class).withNano(0);
        tx.execute(t -> service.renew(100L, renewal(), OPERATOR));
        var after = db.queryForObject("select now()", LocalDateTime.class);
        var start = service.timeline(100L).getStartDate();
        assertFalse(start.isBefore(before), "补签生效时间早于办理时间");
        assertFalse(start.isAfter(after), "补签提交后合同尚未生效");
    }

    @Test
    void expiredRenewalClosesPendingCareBeforeTheNextScan()
    {
        careBeforeRenewal();
        // 到期后合同状态和护理排期都尚未刷新。
        db.update("update contract set end_date=?", now.minusHours(12));
        var completed = db.queryForMap("select * from care_task where id=6");
        var confirmed = db.queryForMap("select * from care_transfer where task_id=6");
        assertEquals("EXPIRED", service.timeline(100L).getStayState());
        tx.execute(t -> service.renew(100L, renewal(), OPERATOR));
        var renewed = service.timeline(100L);
        assertEquals("ACTIVE", renewed.getStayState());
        assertTrue(service.review(100L).getTasks().isEmpty());
        var change = renewed.getChanges().get(0);
        assertEquals(2, change.getCancelledTasks());
        assertEquals(List.of(3,1,3), db.queryForList("select status from care_task order by id", Integer.class));
        assertEquals(3, db.queryForObject("select version from care_task where id=5", Integer.class));
        assertNull(db.queryForObject("select pending_to_id from care_task where id=5", Long.class));
        assertEquals(change.getChangedAt(), db.queryForObject(
            "select cancelled_at from care_transfer where task_id=5", LocalDateTime.class));
        assertEquals(completed, db.queryForMap("select * from care_task where id=6"));
        assertEquals(confirmed, db.queryForMap("select * from care_transfer where task_id=6"));
    }

    @Test
    void continuousRenewalKeepsCareAndHandover()
    {
        careBeforeRenewal();
        var tasks = db.queryForList("select * from care_task order by id");
        var transfers = db.queryForList("select * from care_transfer order by id");
        tx.execute(t -> service.renew(100L, renewal(), OPERATOR));
        assertEquals(0, service.timeline(100L).getChanges().get(0).getCancelledTasks());
        assertEquals(tasks, db.queryForList("select * from care_task order by id"));
        assertEquals(transfers, db.queryForList("select * from care_transfer order by id"));
    }

    @Test
    void failedFeeUpdateRollsBackExpiredRenewalAndCare()
    {
        careBeforeRenewal();
        db.update("update contract set end_date=?,status=2", now.minusHours(12));
        var tasks = db.queryForList("select * from care_task order by id");
        var transfers = db.queryForList("select * from care_transfer order by id");
        var original = service.timeline(100L);
        // 让续签最后一步失败，核对同一事务中先前的变更。
        db.execute("alter table check_in_config add constraint reject_fee_update check (update_by is null)");
        assertThrows(DataIntegrityViolationException.class, () -> tx.execute(t -> service.renew(100L, renewal(), OPERATOR)));
        var restored = service.timeline(100L);
        assertTrue(restored.getChanges().isEmpty());
        assertEquals(original.getContractNumber(), restored.getContractNumber());
        assertEquals(original.getEndDate(), restored.getEndDate());
        assertEquals(original.getStayUntil(), restored.getStayUntil());
        assertEquals(tasks, db.queryForList("select * from care_task order by id"));
        assertEquals(transfers, db.queryForList("select * from care_transfer order by id"));
    }

    @Test
    void oldDetailsDoNotReadTheNextAdmissionsIdentityOrAddress()
    {
        CheckInMapper data = mock(CheckInMapper.class);
        CheckIn closed = new CheckIn();
        closed.setStatus(1);
        closed.setElderId(3L);
        closed.setElderName("原姓名");
        when(data.checkIn(100L)).thenReturn(closed);
        var details = new CheckInServiceImpl(data, mock(FacilityMapper.class), new ContractNumberGenerator(), new ObjectMapper());
        assertEquals("原姓名", details.detail(100L).getCheckInElderVo().getName());
        verify(data, never()).elder(3L);
    }

    @Test
    void familyListAndHealthScopeUseTheSameWindow()
    {
        db.execute("alter table family_watch_link add remark varchar");
        db.execute("alter table device add (device_name varchar, product_key varchar, product_name varchar)");
        db.update("update device set product_name='合成手表'");
        assertEquals(1, health.family(1L).size());
        db.update("update contract set start_date=?", now.plusHours(1));
        assertTrue(health.family(1L).isEmpty());
        assertNull(health.scope(1L, "watch"));
        db.update("update contract set start_date=?,status=0", now.minusHours(1));
        assertEquals(1, health.family(1L).size());
        assertEquals(now.minusHours(1), health.scope(1L, "watch").getSince());
        db.update("update check_in set status=1");
        assertTrue(health.family(1L).isEmpty());
        assertNull(health.scope(1L, "watch"));
    }

    private AbstractStayChange.Move move(long bed, int fee)
    {
        var form = new AbstractStayChange.Move();
        form.setVersion(0);
        form.setBedId(bed);
        form.setRoomId(2L);
        form.setBedFee(BigDecimal.valueOf(fee));
        return form;
    }

    @Test
    void rejectedPriceRollsBackOccupationAndSuccessfulMoveUpdatesBothLocations()
    {
        assertThrows(ServiceException.class, () -> tx.execute(t -> service.move(100L, move(7,150), OPERATOR)));
        assertEquals(List.of(1,0,0), db.queryForList("select bed_status from bed order by id", Integer.class));
        tx.execute(t -> service.move(100L, move(7,200), OPERATOR));
        assertEquals(List.of(0,1,0), db.queryForList("select bed_status from bed order by id", Integer.class));
        assertEquals("B", db.queryForObject("select bed_number from elder", String.class));
        assertEquals("B", service.timeline(100L).getBedNumber());
        assertEquals(200, service.timeline(100L).getBedFee().intValue());
        assertEquals("A", service.timeline(100L).getChanges().get(0).getOldBedNumber());
        assertThrows(ServiceException.class, () -> tx.execute(t -> service.move(100L, move(8,200), OPERATOR)));
        assertEquals(100L, stays.activeByBed(7L));
        assertNull(stays.activeByBed(6L));
    }

    @Test
    void twoSimultaneousMovesHaveOnlyOneWinner() throws Exception
    {
        var pool = Executors.newFixedThreadPool(2);
        var start = new CyclicBarrier(2);
        try
        {
            var attempts = List.of(7L,8L).stream().map(id -> pool.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                try
                {
                    return tx.execute(t -> service.move(100L, move(id,200), OPERATOR));
                }
                catch (ServiceException ex)
                {
                    return 0;
                }
            })).collect(Collectors.toList());
            assertEquals(1, attempts.get(0).get(10,TimeUnit.SECONDS) + attempts.get(1).get(10,TimeUnit.SECONDS));
            assertEquals(1, db.queryForObject("select count(*) from bed where bed_status=1", Integer.class));
            assertEquals(1, db.queryForObject("select count(*) from stay_change", Integer.class));
            assertNotNull(stays.activeByBed(service.timeline(100L).getBedId()));
        }
        finally
        {
            pool.shutdownNow();
        }
    }

    @Test
    void checkoutRechecksEveryPendingItemPreservesRecordsAndCannotGrantAccessToTheNextStay()
    {
        db.update("insert into care_task(id,check_in_id,elder_id,plan_id,plan_name,project_id,project_name,scheduled_at,due_at,shift_no,status)"
            + " values(5,100,3,1,'合成计划',2,'待办',?,?,1,0),(6,100,3,1,'合成计划',3,'已办',?,?,1,1)",now,now,now,now);
        db.update("insert into care_transfer(task_id,kind,to_user_id,operator_id) values(5,1,9,8)");
        db.update("insert into care_order values(8,100,0,'订单',?),(9,90,0,'旧单',?)", now, now);
        db.update("insert into alert_data values(1,null,3,0,2,?),(2,100,0,1,0,?),(3,90,0,1,0,?),(4,null,3,0,0,?)",
            now, now, now, now.minusDays(3));
        var review = service.review(100L);
        assertEquals(1, review.getTasks().size());
        assertEquals(1, review.getOrders().size());
        assertEquals(2, review.getAlerts().size());
        var form = new AbstractStayChange.Checkout();
        form.setVersion(review.getVersion());
        form.setTaskVersions(List.of(review.getTasks().get(0).getTaskVersion()));
        form.setConfirmed(true);
        assertThrows(ServiceException.class, () -> tx.execute(t -> service.checkout(100L, form, OPERATOR)));
        db.update("update care_order set status=1 where id=8");
        assertThrows(ServiceException.class, () -> tx.execute(t -> service.checkout(100L, form, OPERATOR)));
        db.update("update alert_data set status=1 where id in (1,2)");
        db.update("update care_task set version=version+1 where id=5");
        assertThrows(ServiceException.class, () -> tx.execute(t -> service.checkout(100L, form, OPERATOR)));
        form.setTaskVersions(List.of("5:1"));
        form.setConfirmed(false);
        assertThrows(ServiceException.class, () -> tx.execute(t -> service.checkout(100L, form, OPERATOR)));
        form.setConfirmed(true);
        assertNotNull(health.scope(1L, "watch"));
        tx.execute(t -> service.checkout(100L, form, OPERATOR));
        assertNull(health.scope(1L, "watch"));
        assertEquals("CLOSED", service.timeline(100L).getStayState());
        assertEquals(1, service.timeline(100L).getChanges().get(0).getCancelledTasks());
        assertEquals(List.of(3,1), db.queryForList("select status from care_task order by id", Integer.class));
        assertNotNull(db.queryForObject("select cancelled_at from care_transfer", java.time.LocalDateTime.class));
        assertEquals(0, db.queryForObject("select bed_status from bed where id=6", Integer.class));
        assertEquals(2, db.queryForObject("select status from elder", Integer.class));
        assertEquals(3, db.queryForObject("select status from contract", Integer.class));
        assertThrows(ServiceException.class, () -> tx.execute(t -> service.checkout(100L, form, OPERATOR)));
        db.update("update elder set status=1,bed_id=6,bed_number='A'");
        db.update("update bed set bed_status=1 where id=6");
        db.update("insert into check_in(id,elder_id,bed_id,status,start_date,end_date,create_time) values(101,3,6,0,?,?,?)",
            now.minusHours(1), now.plusDays(10), now);
        db.update("insert into contract(id,check_in_id,elder_id,status,start_date,end_date,third_party_phone)"
            + " values(5,101,3,1,?,?,'合成电话')", now.minusHours(1), now.plusDays(10));
        assertEquals(101L, stays.activeByBed(6L));
        assertNull(sql.getMapper(CareTaskMapper.class).activeStay(100L, now));
        assertNull(health.scope(1L, "watch"));
        db.update("insert into family_watch_link values(10,1,101)");
        assertEquals(now, health.scope(1L, "watch").getSince());
        assertEquals(1, stays.search(null,null,false,"CLOSED").size());
    }
}
