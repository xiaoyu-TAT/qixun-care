package com.zzyl.nursing.care;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.care.mapper.CareFamilyMapper;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;

import static com.zzyl.nursing.care.CareFixture.NOW;
import static org.junit.jupiter.api.Assertions.*;

class CareFamilyTest
{
    private CareFixture fixture;
    private JdbcTemplate db;
    private CareFamilyService service;

    @BeforeEach
    void prepare() throws Exception
    {
        fixture = new CareFixture();
        db = fixture.db;
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(db.getDataSource());
        factory.setMapperLocations(new ClassPathResource("mapper/nursing/CareFamilyMapper.xml"));
        service = new CareFamilyService(new SqlSessionTemplate(factory.getObject()).getMapper(CareFamilyMapper.class));
        db.execute("create table family_watch_link(id bigint, member_id bigint, check_in_id bigint)");
        db.execute("create table family_member(id bigint primary key, phone varchar)");
        db.update("insert into family_member values(44,'示例联系方式'), (45,'示例联系方式')");
        db.update("insert into family_watch_link values (66,44,100)");
        db.update("insert into check_in(id,elder_id,bed_id,status) values(101,3,6,1)");
        task(100, 3, 1, NOW.minusHours(2));
        task(100, 3, 2, NOW.minusDays(1));
        task(100, 3, 0, NOW.minusHours(1));
        task(100, 3, 3, NOW.minusMinutes(20));
        task(100, 3, 1, NOW.minusDays(2));
        task(100, 3, 1, NOW.plusMinutes(30));
        task(101, 3, 1, NOW.minusMinutes(50));
        task(100, 4, 1, NOW.minusMinutes(40));
    }

    private void task(long stay, long elder, int status, LocalDateTime when)
    {
        db.update("insert into care_task(check_in_id,elder_id,plan_id,plan_name,project_id,project_name,"
            + "scheduled_at,due_at,shift_no,status,executed_at,executor_id,note) "
            + "values(?,?,4,'内部计划',6,'合成照护',?,?,1,?,?,7,'内部备注')",
            stay, elder, when.minusMinutes(1), when.plusHours(1), status, when);
    }

    @Test
    void onlyExposesCurrentStayResultsWithoutInternalNotesOrStaff() throws Exception
    {
        var feedback = service.feedback(44L, 66L, null, 1, NOW);
        assertEquals(2, feedback.getRecords().size());
        assertFalse(feedback.isHasMore());
        assertEquals(1, feedback.getRecords().get(0).getStatus());
        assertEquals(2, feedback.getRecords().get(1).getStatus());
        var json = new ObjectMapper().findAndRegisterModules().valueToTree(feedback.getRecords().get(0));
        assertEquals(4, json.size());
        assertEquals("合成照护", json.path("projectName").asText());
        assertTrue(json.has("scheduledAt") && json.has("executedAt") && json.has("status"));
        assertEquals(1, service.feedback(44L, 66L, NOW.toLocalDate(), 1, NOW).getRecords().size());
    }

    @Test
    void paginationHasFixedBoundAndRejectsInvalidParameters()
    {
        for (int i = 1; i <= 9; i++) task(100, 3, 1, NOW.minusMinutes(i));
        var first = service.feedback(44L, 66L, null, 1, NOW);
        assertEquals(10, first.getRecords().size());
        assertTrue(first.isHasMore());
        assertEquals(1, service.feedback(44L, 66L, null, 2, NOW).getRecords().size());
        assertThrows(ServiceException.class, () -> service.feedback(44L, 66L, null, 0, NOW));
        assertThrows(ServiceException.class, () -> service.feedback(44L, 66L, NOW.toLocalDate().plusDays(1), 1, NOW));
    }

    @Test
    void currentContactContractBedAndMemberAllRemainRequired()
    {
        assertThrows(ServiceException.class, () -> service.feedback(45L, 66L, null, 1, NOW));
        assertThrows(ServiceException.class, () -> service.feedback(44L, 67L, null, 1, NOW));
        for (String sql : new String[] {
            "update family_member set phone='变更' where id=44",
            "update contract set status=2", "update contract set end_date='2027-01-11'",
            "update check_in set status=1", "update elder set bed_id=5", "update bed set bed_status=0",
            "delete from family_watch_link" })
        {
            fixture.tx.execute(tx -> {
                db.update(sql);
                assertEquals(403, assertThrows(ServiceException.class,
                    () -> service.feedback(44L, 66L, null, 1, NOW)).getCode(), sql);
                tx.setRollbackOnly();
                return null;
            });
        }
    }

    private void createWatch()
    {
        db.execute("create table device(id bigint, bound_elder bigint, binding_version int, "
            + "binding_time timestamp, product_name varchar)");
        db.execute("create table device_data(device_id bigint, binding_version int, binding_location bigint,"
            + "service_id varchar, function_id varchar, data_value varchar, alarm_time timestamp)");
    }

    @Test
    void weeklyWithNoWatchStillShowsCareAndMarksDaysBeforeAdmission()
    {
        createWatch();
        var result = service.week(44L, 66L, null, NOW);
        assertEquals(7, result.getDays().size());
        assertFalse(result.isHasEarlier());
        assertEquals(NOW.toLocalDate().minusDays(6), result.getDays().get(0).getDay());
        assertFalse(result.getDays().get(4).isActive());
        assertEquals(1, result.getDays().get(5).getAbnormal());
        assertEquals(1, result.getDays().get(6).getCompleted());
        assertNull(result.getDays().get(6).getHeartRate());
        assertEquals(1, result.getCompleted());
        assertEquals(1, result.getAbnormal());
        assertThrows(ServiceException.class, () -> service.week(45L, 66L, null, NOW));
        assertThrows(ServiceException.class, () -> service.week(44L, 66L, NOW.toLocalDate().plusDays(1), NOW));
        assertThrows(ServiceException.class, () -> service.week(44L, 66L, NOW.toLocalDate().minusDays(2), NOW));
        assertTrue(service.week(44L, 66L, null, NOW.plusDays(7)).isHasEarlier());
        assertEquals(0, service.week(44L, 66L, null, NOW.plusDays(7)).getCompleted());
    }

    @Test
    void weeklyUsesOnlyCurrentDeviceBindingNumericRecordsAndActualReportTimes()
    {
        createWatch();
        db.update("insert into device values(8,3,2,'2027-01-12 07:00','合成手表'),"
            + "(9,4,2,'2027-01-12','另一手表'),(10,3,2,'2027-01-10','合成设备')");
        String insert = "insert into device_data values(?,?,?,'watch_services',?,?,?)";
        db.update(insert, 8, 2, 3, "HeartRate", "70", NOW);
        db.update(insert, 8, 2, 3, "HeartRate", "75.2", NOW.minusMinutes(5));
        db.update(insert, 8, 2, 3, "HeartRate", "未知", NOW.minusMinutes(15));
        db.update(insert, 8, 2, 3, "HeartRate", "12", NOW.plusSeconds(1));
        db.update(insert, 8, 1, 3, "HeartRate", "11", NOW.minusHours(1));
        db.update(insert, 8, 2, 4, "HeartRate", "11", NOW.minusHours(1));
        db.update(insert, 8, 2, 3, "HeartRate", "11", NOW.minusHours(4));
        db.update(insert, 9, 2, 4, "HeartRate", "11", NOW);
        db.update(insert, 10, 2, 3, "HeartRate", "11", NOW);
        db.update(insert, 8, 2, 3, "BodyTemp", "36.51", NOW);
        db.update(insert, 8, 2, 3, "xueyang", "0", NOW);
        var today = service.week(44L, 66L, null, NOW).getDays().get(6);
        assertEquals(0, new BigDecimal("72.6").compareTo(today.getHeartRate()));
        assertEquals(0, new BigDecimal("36.51").compareTo(today.getTemperature()));
        assertEquals(0, BigDecimal.ZERO.compareTo(today.getOxygen()));
        db.update("update device set binding_version=3");
        assertNull(service.week(44L, 66L, null, NOW).getDays().get(6).getHeartRate());
    }
}
