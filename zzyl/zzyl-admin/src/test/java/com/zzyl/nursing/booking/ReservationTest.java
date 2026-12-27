package com.zzyl.nursing.booking;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zzyl.nursing.assistant.data.mapper.AssistantDataMapper;
import java.util.Map;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.ClassPathResource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

class ReservationTest extends FamilyBookingTestBase
{
    private static final String URL = "/member/reservation";
    private static final ObjectMapper JSON = new ObjectMapper();

    @BeforeEach
    void prepare()
    {
        db.execute("create table if not exists reservation_slot(id bigint auto_increment primary key, "
            + "visit_type int, visit_time timestamp, capacity int, booked int default 0, enabled int, "
            + "revision int default 0, update_by bigint, unique (visit_type,visit_time))");
        db.execute("create table if not exists reservation(id bigint auto_increment primary key, member_id bigint, "
            + "slot_id bigint, visit_type int, visit_time timestamp, status int, visitor_name varchar, family_name varchar, "
            + "mobile_tail char(4), elder_id bigint, check_in_id bigint, cancel_time timestamp, "
            + "completed_by bigint, completed_at timestamp)");
        db.update("delete from reservation");
        db.update("delete from reservation_slot");
        db.update("insert into reservation_slot(id,visit_type,visit_time,capacity,enabled) values "
            + "(12,0,?,1,1),(13,1,?,3,1)", day.atTime(10, 0), day.atTime(10, 0));
    }

    private ResultActions submit(int type) throws Exception
    {
        String body = JSON.writeValueAsString(Map.of("name", "测试访客", "mobile", "13" + "0".repeat(9),
            "visitor", "填表人输入的名称", "type", type, "time", day + " 10:00:00", "elderId", 42, "linkId", 88,
            "memberId", 99, "status", 1, "checkInId", 92));
        return mvc.perform(post(URL).contentType("application/json").content(body));
    }

    @Test
    void reservationFailureIncludesSafeNextStepAndKeepsBusinessCode() throws Exception
    {
        submit(0).andExpect(jsonPath("$.code").value(200));
        submit(0).andExpect(jsonPath("$.code").value(500)).andExpect(jsonPath("$.reason").value("DUPLICATE"));
        member(2);
        submit(0).andExpect(jsonPath("$.code").value(500)).andExpect(jsonPath("$.reason").value("FULL"));
        db.update("update reservation_slot set enabled=0 where id=12");
        submit(0).andExpect(jsonPath("$.reason").value("UNAVAILABLE"));
        for (int i = 0; i < 3; i++)
            db.update("insert into reservation(member_id,cancel_time) values(2,?)", day.minusDays(1).atTime(12, 0));
        submit(0).andExpect(jsonPath("$.code").value(500)).andExpect(jsonPath("$.reason").value("CANCEL_LIMIT"));
        assertEquals(1, db.queryForObject("select sum(booked) from reservation_slot", Integer.class));
    }

    @Test
    void concurrentLastSeatHasOneWinnerAndNeverCreatesAnElderLinkForATour() throws Exception
    {
        int winners = compete(8, () -> {
            var result = submit(0).andReturn();
            int code = JSON.readTree(result.getResponse().getContentAsByteArray()).get("code").asInt();
            assertTrue(code == 200 || code == 500);
            return code == 200 ? 1 : 0;
        });
        assertEquals(1, winners);
        assertEquals(1, db.queryForObject("select booked from reservation_slot where id=12", Integer.class));
        var booking = db.queryForMap("select * from reservation");
        assertNotEquals(99L, booking.get("member_id"));
        assertNull(booking.get("elder_id"));
        assertNull(booking.get("check_in_id"));
        assertEquals("0000", booking.get("mobile_tail"));
        assertEquals(0, booking.get("status"));
    }

    @Test
    void visitIsBoundToCurrentFamilyLinkAndOnlyReservesOneSeat() throws Exception
    {
        member(2);
        submit(1).andExpect(jsonPath("$.code").value(403));
        member(1);
        submit(1).andExpect(jsonPath("$.code").value(200));
        submit(1).andExpect(jsonPath("$.code").value(500));
        var visit = db.queryForMap("select * from reservation");
        assertEquals(1L, visit.get("member_id"));
        assertEquals(91L, visit.get("check_in_id"));
        assertEquals(42L, visit.get("elder_id"));
        assertEquals("测试访客", visit.get("visitor_name"));
        assertNull(visit.get("family_name"));
        assertEquals(1, db.queryForObject("select booked from reservation_slot where id=13", Integer.class));
    }

    @Test
    void rechecksEndDateContactStayAndCancellationLimitBeforeTakingASeat() throws Exception
    {
        db.update("update contract set end_date=?", day.atTime(9, 30));
        submit(1).andExpect(jsonPath("$.code").value(403));
        db.update("update contract set end_date=?,third_party_phone='另一个联系人'", day.plusDays(2));
        submit(1).andExpect(jsonPath("$.code").value(403));
        db.update("update contract set third_party_phone='测试联系1'");
        db.update("update family_watch_link set id=99");
        submit(1).andExpect(jsonPath("$.code").value(403));
        db.update("update reservation_slot set enabled=0 where id=12");
        submit(0).andExpect(jsonPath("$.code").value(500));
        db.update("update reservation_slot set enabled=1");
        for (int i = 0; i < 3; i++)
            db.update("insert into reservation(member_id,cancel_time) values(1,?)", day.minusDays(1).atTime(12, 0));
        submit(0).andExpect(jsonPath("$.code").value(500));
        assertEquals(0, db.queryForObject("select sum(booked) from reservation_slot", Integer.class));
        db.update("update reservation set cancel_time=?", day.minusDays(2).atTime(23, 59));
        submit(0).andExpect(jsonPath("$.code").value(200));
    }

    @Test
    void insertionFailureRollsBackSlotAndNeverReturnsTheDatabaseError() throws Exception
    {
        db.execute("alter table reservation add constraint simulated_failure check (status is null)");
        try
        {
            submit(0).andExpect(jsonPath("$.code").value(500))
                .andExpect(jsonPath("$.msg").value("服务暂时不可用，请稍后重试。若问题持续，请联系管理员。"));
            assertEquals(0, db.queryForObject("select sum(booked) from reservation_slot", Integer.class));
        }
        finally
        {
            db.execute("alter table reservation drop constraint simulated_failure");
        }
    }

    @Test
    void myPageIsPrivateAndCancellationReleasesExactlyOneSeat() throws Exception
    {
        submit(0).andExpect(jsonPath("$.code").value(200));
        submit(1).andExpect(jsonPath("$.code").value(200));
        long id = db.queryForObject("select id from reservation where slot_id=12", Long.class);
        String cancel = URL + "/" + id + "/cancel";
        member(2);
        mvc.perform(get(URL + "/page")).andExpect(jsonPath("$.data.total").value(0));
        mvc.perform(put(cancel)).andExpect(jsonPath("$.code").value(403));
        member(1);
        mvc.perform(get(URL + "/page").param("pageSize","1").param("status","0"))
            .andExpect(jsonPath("$.data.total").value(2)).andExpect(jsonPath("$.data.rows.length()").value(1))
            .andExpect(jsonPath("$.data.rows[0].mobile").value("*******0000"))
            .andExpect(jsonPath("$.data.rows[0].visitor").value("合成长者"))
            .andExpect(jsonPath("$.data.rows[0].memberId").doesNotExist());
        mvc.perform(get(URL + "/page").param("pageSize","1001")).andExpect(jsonPath("$.code").value(400));
        int wins = compete(4, () -> {
            member(1);
            var result = mvc.perform(put(cancel)).andReturn();
            int code = JSON.readTree(result.getResponse().getContentAsByteArray()).get("code").asInt();
            return code == 200 ? 1 : 0;
        });
        assertEquals(1, wins);
        assertEquals(0, db.queryForObject("select booked from reservation_slot where id=12", Integer.class));
        assertEquals(1, db.queryForObject("select count(*) from reservation where cancel_time is not null", Integer.class));
        mvc.perform(get(URL + "/page").param("status","2")).andExpect(jsonPath("$.data.total").value(1));
        member(2);
        submit(0).andExpect(jsonPath("$.code").value(200));
    }

    @Test
    void staffCanOnlyConfirmAnActiveVisitWithinItsSlotAndMembersSeeExpiry() throws Exception
    {
        submit(1).andExpect(jsonPath("$.code").value(200));
        long id = db.queryForObject("select id from reservation", Long.class);
        String path = "/nursing/reservation/" + id + "/complete";
        String list = "/nursing/reservation/list";
        String read = "nursing:reservation:list", complete = "nursing:reservation:complete";
        employee(read);
        mvc.perform(get(list).param("date", day.toString()).param("type","1"))
            .andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.rows[0].confirmable").value(false));
        mvc.perform(put(path)).andExpect(jsonPath("$.code").value(403));
        employee(read, complete);
        mvc.perform(put(path)).andExpect(jsonPath("$.code").value(500));
        var now = java.time.LocalDateTime.now(ZONE);
        db.update("update reservation set visit_time=?", now.minusMinutes(31));
        mvc.perform(put(path)).andExpect(jsonPath("$.code").value(500));
        member(1);
        mvc.perform(get(URL + "/page").param("status","3")).andExpect(jsonPath("$.data.total").value(1))
            .andExpect(jsonPath("$.data.rows[0].status").value(3));
        mvc.perform(put(URL + "/" + id + "/cancel")).andExpect(jsonPath("$.code").value(500));
        db.update("update reservation set visit_time=?", now.minusMinutes(1));
        db.update("update contract set status=3");
        mvc.perform(get(URL + "/page")).andExpect(jsonPath("$.data.rows[0].visitor").value("关联已失效"));
        employee(read, complete);
        mvc.perform(put(path)).andExpect(jsonPath("$.code").value(500));
        db.update("update contract set status=1");
        mvc.perform(put(path)).andExpect(jsonPath("$.code").value(200));
        mvc.perform(put(path)).andExpect(jsonPath("$.code").value(500));
        assertEquals(7L, db.queryForObject("select completed_by from reservation", Long.class));
        assertEquals(1, db.queryForObject("select status from reservation", Integer.class));
    }

    @Test
    void assistantOnlyListsPendingVisitsWithAValidFamilyLinkForThisExactStay() throws Exception
    {
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(db.getDataSource());
        factory.setMapperLocations(new ClassPathResource("mapper/nursing/AssistantDataMapper.xml"));
        var assistant = new SqlSessionTemplate(factory.getObject()).getMapper(AssistantDataMapper.class);
        submit(1).andExpect(jsonPath("$.code").value(200));
        long id = db.queryForObject("select id from reservation", Long.class);
        db.update("insert into reservation(member_id, status, visit_type, visitor_name, elder_id, check_in_id, visit_time) "
            + "values (1,0,0,'误填长者的参观单',42,91,?), (1,0,1,'前次入住',42,90,?), (1,1,1,'已到访',42,91,?)",
            day.atTime(9, 0), day.atTime(11, 0), day.atTime(12, 0));
        var list = assistant.visits(day, day.plusDays(1), 21);
        assertEquals(1, list.size());
        assertEquals(3, list.get(0).size());
        assertTrue(list.get(0).containsValue(day + " 10:00"));
        db.update("update contract set status=3");
        assertTrue(assistant.visits(day, day.plusDays(1), 21).isEmpty());
        db.update("update contract set status=1");
        mvc.perform(put(URL + "/" + id + "/cancel")).andExpect(jsonPath("$.code").value(200));
        assertTrue(assistant.visits(day, day.plusDays(1), 21).isEmpty());
    }
}
