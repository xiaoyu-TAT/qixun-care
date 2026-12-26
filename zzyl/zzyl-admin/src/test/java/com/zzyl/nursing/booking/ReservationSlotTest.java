package com.zzyl.nursing.booking;

import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

class ReservationSlotTest extends BookingTestBase
{
    private static final String LIST = "nursing:reservation:list", EDIT = "nursing:reservation:edit";
    private static final String ADMIN = "/nursing/reservation/slots", FAMILY = "/member/reservation/countByTime";
    private static final ZoneId SHANGHAI = ZoneId.of("Asia/Shanghai");
    private final LocalDate tomorrow = LocalDate.now(SHANGHAI).plusDays(1);

    @BeforeEach
    void prepare()
    {
        db.execute("create table if not exists reservation_slot(id bigint auto_increment primary key, "
            + "visit_type int, visit_time timestamp, capacity int, booked int default 0, enabled int, "
            + "revision int default 0, update_by bigint, unique (visit_type,visit_time))");
        db.update("delete from reservation_slot");
        employee(LIST, EDIT);
    }

    private ResultActions change(int type, String time, int capacity, Integer revision, int enabled) throws Exception
    {
        String form = String.format("{\"type\":%d,\"time\":\"%s %s\",\"capacity\":%d,\"enabled\":%d,"
            + "\"revision\":%s,\"booked\":75}", type, tomorrow, time, capacity, enabled, revision);
        return mvc.perform(put(ADMIN).contentType("application/json").content(form));
    }

    private ResultActions available(int type) throws Exception
    {
        String day = Long.toString(tomorrow.atStartOfDay(SHANGHAI).toInstant().toEpochMilli());
        return mvc.perform(get(FAMILY).param("time", day).param("type", Integer.toString(type)));
    }

    @Test
    void membersOnlySeeOpenFutureSlotsForTheRequestedTypeWithRemainingCapacity() throws Exception
    {
        change(0, "09:00:00", 5, null, 1).andExpect(jsonPath("$.code").value(200));
        change(0, "09:30:00", 2, null, 0).andExpect(jsonPath("$.code").value(200));
        change(1, "09:00:00", 1, null, 1).andExpect(jsonPath("$.code").value(200));
        db.update("update reservation_slot set booked=1 where enabled=1");
        member(21);
        available(0).andExpect(jsonPath("$.data.length()").value(1)).andExpect(jsonPath("$.data[0].count").value(4))
            .andExpect(jsonPath("$.data[0].time").value(tomorrow.atTime(9, 0).atZone(SHANGHAI).toInstant().toEpochMilli()))
            .andExpect(jsonPath("$.data[0].booked").doesNotExist());
        available(1).andExpect(jsonPath("$.data[0].count").value(0));
        available(2).andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void onlyAuthorizedStaffCanChangeHalfHourSlotsWithoutOverwritingNewerCapacity() throws Exception
    {
        employee(LIST);
        change(0, "09:00:00", 5, null, 1).andExpect(jsonPath("$.code").value(403));
        employee(LIST, EDIT);
        change(1, "09:12:00", 5, null, 1).andExpect(jsonPath("$.code").value(400));
        change(1, "09:00:00", 0, null, 1).andExpect(jsonPath("$.code").value(400));
        change(1, "09:00:00", 3, null, 1).andExpect(jsonPath("$.code").value(200));
        change(1, "09:00:00", 4, null, 1).andExpect(jsonPath("$.code").value(500));
        db.update("update reservation_slot set booked=2");
        change(1, "09:00:00", 1, 0, 1).andExpect(jsonPath("$.code").value(500));
        change(1, "09:00:00", 2, 0, 0).andExpect(jsonPath("$.code").value(200));
        change(1, "09:00:00", 6, 0, 1).andExpect(jsonPath("$.code").value(500));
        mvc.perform(get(ADMIN).param("date", tomorrow.toString())).andExpect(jsonPath("$.data[0].capacity").value(2))
            .andExpect(jsonPath("$.data[0].enabled").value(0)).andExpect(jsonPath("$.data[0].revision").value(1));
        assertEquals(7L, db.queryForObject("select update_by from reservation_slot", Long.class));
    }
}
