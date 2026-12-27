package com.zzyl.nursing.booking;

import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

class OrderReviewTest extends OrderTestBase
{
    private ResultActions review(long id, int rating, String note) throws Exception
    {
        return send(ORDERS + "/" + id + "/review", Map.of("rating", rating, "reviewNote", note, "memberId", 1));
    }

    @Test
    void onlyBoundOwnerMayReviewCompletedOrderIncludingLegacyOrders() throws Exception
    {
        long id = create();
        for (int state : new int[]{0, 2, 3, 4})
        {
            db.update("update care_order set status=?", state);
            review(id, 4, "合成评价").andExpect(jsonPath("$.code").value(409));
        }
        db.update("update care_order set status=1, service_note='历史反馈'");
        member(2);
        review(id, 4, "代评").andExpect(jsonPath("$.code").value(409));
        member(1);
        send(ORDERS + "/" + id + "/review", Map.of("rating", 2.5)).andExpect(jsonPath("$.code").value(400));
        send(ORDERS + "/" + id + "/review", Map.of()).andExpect(jsonPath("$.code").value(400));
        review(id, 0, "").andExpect(jsonPath("$.code").value(400));
        review(id, 6, "").andExpect(jsonPath("$.code").value(400));
        review(id, 4, "长".repeat(201)).andExpect(jsonPath("$.code").value(400));
        mvc.perform(get(ORDERS + "/" + id)).andExpect(jsonPath("$.data.canReview").value(true))
            .andExpect(jsonPath("$.data.startedAt").doesNotExist())
            .andExpect(jsonPath("$.data.serviceNote").value("历史反馈"));
        db.update("update family_watch_link set id=89");
        review(id, 4, "已解绑").andExpect(jsonPath("$.code").value(409));
        mvc.perform(get(ORDERS + "/" + id)).andExpect(jsonPath("$.data.canReview").value(false));
        assertNull(db.queryForObject("select rating from care_order", Integer.class));
    }

    @Test
    void concurrentReviewsLeaveOneImmutableRatingAndDoNotChangeBilling() throws Exception
    {
        long id = create();
        db.update("update care_order set status=1, service_note='历史反馈'");
        db.update("insert into care_bill(order_id,amount) values (?,12.50)", id);
        var number = new AtomicInteger();
        assertEquals(1, compete(5, () -> {
            member(1);
            int n = number.incrementAndGet();
            int code = response(review(id, n, "  合成评价" + n + "  ")).get("code").asInt();
            assertTrue(code == 200 || code == 409);
            return code == 200 ? 1 : 0;
        }));
        var saved = db.queryForMap("select * from care_order");
        assertNotNull(saved.get("reviewed_at"));
        String note = "合成评价" + saved.get("rating");
        assertEquals(note, saved.get("review_note"));
        review(id, 1, "覆盖").andExpect(jsonPath("$.code").value(409));
        assertEquals(id, create());
        mvc.perform(get(ORDERS + "/" + id)).andExpect(jsonPath("$.data.canReview").value(false))
            .andExpect(jsonPath("$.data.reviewNote").value(note))
            .andExpect(jsonPath("$.data.reviewedAt").isString())
            .andExpect(jsonPath("$.data.rating").value(saved.get("rating")))
            .andExpect(jsonPath("$.data.serviceNote").value("历史反馈"));
        assertNull(db.queryForObject("select confirmed_at from care_bill", java.sql.Timestamp.class));
        employee("nursing:order:list");
        mvc.perform(get("/nursing/order/list")).andExpect(jsonPath("$.rows[0].reviewNote").value(note))
            .andExpect(jsonPath("$.rows[0].rating").value(saved.get("rating")));
        db.update("delete from family_watch_link");
        member(1);
        mvc.perform(get(ORDERS + "/" + id)).andExpect(jsonPath("$.data.reviewNote").doesNotExist())
            .andExpect(jsonPath("$.data.rating").doesNotExist())
            .andExpect(jsonPath("$.data.reviewedAt").doesNotExist());
    }
}
