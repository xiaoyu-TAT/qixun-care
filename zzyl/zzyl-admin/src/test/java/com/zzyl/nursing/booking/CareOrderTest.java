package com.zzyl.nursing.booking;

import java.math.BigDecimal;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

class CareOrderTest extends OrderTestBase
{
    @Test
    void quoteAndSubmitUseCurrentPriceStayAndSessionOnly() throws Exception
    {
        var request = form();
        request.put("amount", 1);
        request.put("memberId", 2);
        request.put("checkInId", 92);
        request.put("status", 1);
        send(ORDERS + "/check", request).andExpect(jsonPath("$.data.amount").value(12.50))
            .andExpect(jsonPath("$.data.projectName").value("合成护理"))
            .andExpect(jsonPath("$.data.elderName").value("合成长者"))
            .andExpect(jsonPath("$.data.serviceTime").value(day + " 10:30:00"))
            .andExpect(jsonPath("$.data.checkInId").doesNotExist())
            .andExpect(jsonPath("$.data.linkId").doesNotExist());
        assertEquals(0, db.queryForObject("select count(*) from care_order", Integer.class));
        long id = response(send(ORDERS, request)).at("/data/id").asLong();
        assertTrue(id > 0);
        db.update("update nursing_project set price=999, name='已改名'");
        var row = db.queryForMap("select * from care_order where id=?", id);
        assertEquals(1L, row.get("member_id"));
        assertEquals(91L, row.get("check_in_id"));
        assertEquals(0, row.get("status"));
        assertEquals("合成护理", row.get("project_name"));
        assertEquals(new BigDecimal("12.50"), row.get("amount"));
        assertEquals(0, db.queryForObject("select count(*) from care_bill", Integer.class));
        assertEquals(id, create());
    }

    @Test
    void rejectsCrossMemberStaleLinkExpiredStayAndInvalidTime() throws Exception
    {
        member(2);
        send(ORDERS + "/check", form()).andExpect(jsonPath("$.code").value(403));
        send(ORDERS, form()).andExpect(jsonPath("$.code").value(403));
        member(1);
        var request = form();
        request.put("serviceTime", day.minusDays(2) + " 09:00:00");
        send(ORDERS, request).andExpect(jsonPath("$.code").value(400));
        request.put("serviceTime", day.plusDays(5) + " 09:00:00");
        send(ORDERS, request).andExpect(jsonPath("$.code").value(403));
        request = form();
        request.put("linkId", 89);
        send(ORDERS, request).andExpect(jsonPath("$.code").value(403));
        db.update("update contract set third_party_phone='已变更'");
        send(ORDERS, form()).andExpect(jsonPath("$.code").value(403));
        assertEquals(0, db.queryForObject("select count(*) from care_order", Integer.class));
    }

    @Test
    void rejectsChangedTermsAndUnavailableServiceAtSubmission() throws Exception
    {
        var request = form();
        request.remove("requestId");
        send(ORDERS, request).andExpect(jsonPath("$.code").value(400));
        for (String change : new String[]{"unit='小时'", "name='已调整'", "price=11", "status=0", "price=null", "price=-1"})
        {
            db.update("update nursing_project set name='合成护理',unit='次',price=12.50,status=1 where id=8");
            db.update("update nursing_project set " + change + " where id=8");
            send(ORDERS, form()).andExpect(jsonPath("$.code").value(409));
        }
        assertEquals(0, db.queryForObject("select count(*) from care_order", Integer.class));
    }

    @Test
    void concurrentRetriesReturnOneOrderAndRejectReuseForDifferentTerms() throws Exception
    {
        Set<Long> ids = ConcurrentHashMap.newKeySet();
        assertEquals(8, compete(8, () -> {
            member(1);
            ids.add(create());
            return 1;
        }));
        assertEquals(1, ids.size());
        var mismatch = form();
        mismatch.put("serviceTime", day + " 11:00:00");
        send(ORDERS, mismatch).andExpect(jsonPath("$.code").value(409));
        assertEquals(1, db.queryForObject("select count(*) from care_order", Integer.class));
    }

    @Test
    void retryAfterUnbindingAndCancellationReturnsOriginalIdWithoutReopeningOrRebilling() throws Exception
    {
        long id = create();
        db.update("delete from family_watch_link");
        assertEquals(id, create());
        mvc.perform(post(ORDERS + "/" + id + "/cancel"))
            .andExpect(jsonPath("$.code").value(200));
        assertEquals(id, create());
        assertEquals(2, db.queryForObject("select status from care_order", Integer.class));
        assertEquals(0, db.queryForObject("select count(*) from care_bill", Integer.class));
    }

    @Test
    void differentRequestKeysCannotDoubleBookTheSameService() throws Exception
    {
        var n = new AtomicInteger();
        assertEquals(1, compete(6, () -> {
            member(1);
            var request = form();
            request.put("requestId", "synthetic-request-" + n.incrementAndGet());
            int code = response(send(ORDERS, request)).get("code").asInt();
            assertTrue(code == 200 || code == 409);
            return code == 200 ? 1 : 0;
        }));
        assertEquals(1, db.queryForObject("select count(*) from care_order", Integer.class));
    }
}
