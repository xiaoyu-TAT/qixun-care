package com.zzyl.nursing.booking;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

class MemberOrderTest extends OrderTestBase
{
    @Test
    void onlyOwnerMayListReadOrCancelAndCancellationMakesNoBill() throws Exception
    {
        long id = create();
        String detail = ORDERS + "/" + id;
        String page = ORDERS + "/order/page";
        member(2);
        mvc.perform(get(page).param("memberId", "1")).andExpect(jsonPath("$.data.total").value(0));
        mvc.perform(get(detail)).andExpect(jsonPath("$.code").value(403));
        mvc.perform(post(detail + "/cancel")).andExpect(jsonPath("$.code").value(409));
        member(1);
        mvc.perform(get(page).param("status", "0").param("pageSize", "1"))
            .andExpect(jsonPath("$.data.total").value(1)).andExpect(jsonPath("$.data.rows[0].id").value(id))
            .andExpect(jsonPath("$.data.rows[0].elderName").value("合成长者"))
            .andExpect(jsonPath("$.data.rows[0].serviceTime").value(day + " 10:30:00"))
            .andExpect(jsonPath("$.data.rows[0].linkId").doesNotExist())
            .andExpect(jsonPath("$.data.rows[0].requestId").doesNotExist())
            .andExpect(jsonPath("$.data.rows[0].bedNumber").doesNotExist());
        mvc.perform(get(page).param("status", "5")).andExpect(jsonPath("$.code").value(400));
        mvc.perform(get(detail)).andExpect(jsonPath("$.data.amount").value(12.50));
        mvc.perform(post(detail + "/cancel")).andExpect(jsonPath("$.code").value(200));
        mvc.perform(post(detail + "/cancel")).andExpect(jsonPath("$.code").value(409));
        mvc.perform(get(page).param("status", "0")).andExpect(jsonPath("$.data.total").value(0));
        mvc.perform(get(detail)).andExpect(jsonPath("$.data.status").value(2))
            .andExpect(jsonPath("$.data.cancelTime").isString());
        assertEquals(0, db.queryForObject("select count(*) from care_bill", Integer.class));
        var rebook = form();
        rebook.put("requestId", "another-order-request");
        send(ORDERS, rebook).andExpect(jsonPath("$.code").value(200));
        mvc.perform(get(page).param("pageSize", "1").param("pageNum", "2"))
            .andExpect(jsonPath("$.data.total").value(2)).andExpect(jsonPath("$.data.rows[0].id").value(id));
    }

    @Test
    void previousOrderRetainsItsPriceButHidesResidentAndServiceNoteAfterUnbinding() throws Exception
    {
        long id = create();
        db.update("update care_order set status=1,service_note='测试服务记录'");
        db.update("delete from nursing_project");
        db.update("update family_watch_link set id=89");
        mvc.perform(get(ORDERS + "/" + id))
            .andExpect(jsonPath("$.data.elderName").value("关联已失效"))
            .andExpect(jsonPath("$.data.projectName").value("合成护理"))
            .andExpect(jsonPath("$.data.amount").value(12.50))
            .andExpect(jsonPath("$.data.serviceNote").doesNotExist());
        mvc.perform(post(ORDERS + "/" + id + "/cancel")).andExpect(jsonPath("$.code").value(409));
    }
}
