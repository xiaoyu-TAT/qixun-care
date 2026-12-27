package com.zzyl.nursing.booking;

import java.time.LocalDateTime;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

class MemberBillTest extends OrderTestBase
{
    private static final String BILL = "/member/bill";

    private long fulfill() throws Exception
    {
        long order = create();
        db.update("update care_order set service_time=?", LocalDateTime.now(ZONE).minusMinutes(1));
        employee("nursing:order:list", "nursing:order:start", "nursing:order:complete");
        mvc.perform(put("/nursing/order/" + order + "/start")).andExpect(jsonPath("$.code").value(200));
        mvc.perform(put("/nursing/order/" + order + "/complete").contentType("application/json")
            .content("{\"note\":\"模拟记录\"}")).andExpect(jsonPath("$.code").value(200));
        member(1);
        return db.queryForObject("select id from care_bill", Long.class);
    }

    @Test
    void billReadAndConfirmationAreIsolatedAndExposeNoPaymentInformation() throws Exception
    {
        long id = fulfill();
        String detail = BILL + "/" + id;
        member(2);
        mvc.perform(get(BILL + "/page/").param("memberId", "1")).andExpect(jsonPath("$.data.total").value(0));
        mvc.perform(get(detail)).andExpect(jsonPath("$.code").value(403));
        mvc.perform(put(detail + "/confirm")).andExpect(jsonPath("$.code").value(409));
        member(1);
        mvc.perform(get(detail)).andExpect(jsonPath("$.data.id").value(id))
            .andExpect(jsonPath("$.data.amount").value(12.50))
            .andExpect(jsonPath("$.data.elderName").value("合成长者"))
            .andExpect(jsonPath("$.data.serviceNote").value("模拟记录"))
            .andExpect(jsonPath("$.data.confirmedAt").doesNotExist())
            .andExpect(jsonPath("$.data.paid").doesNotExist());
        db.update("delete from family_watch_link");
        mvc.perform(get(detail)).andExpect(jsonPath("$.data.elderName").value("关联已失效"))
            .andExpect(jsonPath("$.data.serviceNote").doesNotExist());
        assertEquals(1, compete(5, () -> {
            member(1);
            int code = response(mvc.perform(put(detail + "/confirm"))).get("code").asInt();
            assertTrue(code == 200 || code == 409);
            return code == 200 ? 1 : 0;
        }));
        mvc.perform(get(detail)).andExpect(jsonPath("$.data.confirmedAt").isString());
        mvc.perform(get(BILL + "/page").param("confirmed","0")).andExpect(jsonPath("$.data.total").value(0));
        mvc.perform(get(BILL + "/page").param("confirmed","1")).andExpect(jsonPath("$.data.total").value(1));
    }

    @Test
    void billPageFiltersByBillingMonthAndBoundElder() throws Exception
    {
        long id = fulfill();
        String period = YearMonth.now(ZONE).toString();
        mvc.perform(get(BILL + "/page").param("month", period).param("elderId", "42"))
            .andExpect(jsonPath("$.data.rows[0].id").value(id));
        mvc.perform(get(BILL + "/page").param("month", "2001-10")).andExpect(jsonPath("$.data.total").value(0));
        mvc.perform(get(BILL + "/page").param("month", "2026-13")).andExpect(jsonPath("$.code").value(400));
        mvc.perform(get(BILL + "/page").param("confirmed", "3")).andExpect(jsonPath("$.code").value(400));
        mvc.perform(get(BILL + "/page").param("elderId", "43")).andExpect(jsonPath("$.data.total").value(0));
        db.update("update check_in set status=1");
        mvc.perform(get(BILL + "/page").param("elderId", "42")).andExpect(jsonPath("$.data.total").value(0));
    }
}
