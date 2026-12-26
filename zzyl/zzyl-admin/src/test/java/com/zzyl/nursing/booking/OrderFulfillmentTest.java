package com.zzyl.nursing.booking;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

class OrderFulfillmentTest extends OrderTestBase
{
    private static final String ADMIN = "/nursing/order";
    private static final String LIST = "nursing:order:list";
    private static final String COMPLETE = "nursing:order:complete";

    private ResultActions complete(long id, String note) throws Exception
    {
        return mvc.perform(put(ADMIN + "/" + id + "/complete").contentType("application/json")
            .content(JSON.writeValueAsString(Map.of("note", note, "amount", 2, "completedBy", 9))));
    }

    private long due() throws Exception
    {
        long id = create();
        db.update("update care_order set service_time=? where id=?", LocalDateTime.now(ZONE).minusMinutes(1), id);
        return id;
    }

    @Test
    void staffMustHavePermissionAndRecheckDueTimeAndFamily() throws Exception
    {
        long id = create();
        employee();
        mvc.perform(get(ADMIN + "/list")).andExpect(jsonPath("$.code").value(403));
        employee(LIST);
        mvc.perform(get(ADMIN + "/list").param("date", day.toString()).param("status", "0"))
            .andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.rows[0].bedNumber").value("合成床位"))
            .andExpect(jsonPath("$.rows[0].canComplete").value(false));
        complete(id, "测试记录").andExpect(jsonPath("$.code").value(403));
        employee(COMPLETE);
        complete(id, "测试记录").andExpect(jsonPath("$.code").value(403));
        employee(LIST, COMPLETE);
        complete(id, " ").andExpect(jsonPath("$.code").value(400));
        complete(id, "测试记录").andExpect(jsonPath("$.code").value(409));
        db.update("update care_order set service_time=?", LocalDateTime.now(ZONE).minusMinutes(1));
        db.update("delete from family_watch_link");
        complete(id, "测试记录").andExpect(jsonPath("$.code").value(409));
        mvc.perform(put(ADMIN + "/" + id + "/cancel")).andExpect(jsonPath("$.code").value(403));
        employee(LIST, "nursing:order:cancel");
        mvc.perform(put(ADMIN + "/" + id + "/cancel")).andExpect(jsonPath("$.code").value(200));
        mvc.perform(put(ADMIN + "/" + id + "/cancel")).andExpect(jsonPath("$.code").value(409));
        assertEquals(7L, db.queryForObject("select cancelled_by from care_order", Long.class));
        assertEquals(0, db.queryForObject("select count(*) from care_bill", Integer.class));
    }

    @Test
    void concurrentCompletionsCreateOneBillFromTheOrderSnapshot() throws Exception
    {
        long id = due();
        db.update("update nursing_project set price=90");
        assertEquals(1, compete(6, () -> {
            employee(LIST, COMPLETE);
            int code = response(complete(id, " 已按约完成 ")).get("code").asInt();
            assertTrue(code == 200 || code == 409);
            return code == 200 ? 1 : 0;
        }));
        var row = db.queryForMap("select * from care_order");
        assertEquals(1, row.get("status"));
        assertEquals(7L, row.get("completed_by"));
        assertNotNull(row.get("completed_at"));
        assertEquals("已按约完成", row.get("service_note"));
        var bill = db.queryForMap("select * from care_bill");
        assertEquals(id, bill.get("order_id"));
        assertEquals(new BigDecimal("12.50"), bill.get("amount"));
        assertNull(bill.get("confirmed_at"));
        employee(LIST);
        mvc.perform(get(ADMIN + "/list")).andExpect(jsonPath("$.rows[0].billId").value(bill.get("id")))
            .andExpect(jsonPath("$.rows[0].completedBy").value(7));
    }

    @Test
    void cancellationAndFulfillmentCompeteForSameTransition() throws Exception
    {
        long id = due();
        AtomicInteger side = new AtomicInteger();
        assertEquals(1, compete(2, () -> {
            ResultActions result;
            if (side.getAndIncrement() == 0)
            {
                employee(LIST, COMPLETE);
                result = complete(id, "已按约完成");
            }
            else
            {
                member(1);
                result = mvc.perform(post(ORDERS + "/" + id + "/cancel"));
            }
            int code = response(result).get("code").asInt();
            assertTrue(code == 200 || code == 409);
            return code == 200 ? 1 : 0;
        }));
        int status = db.queryForObject("select status from care_order", Integer.class);
        assertEquals(status == 1 ? 1 : 0, db.queryForObject("select count(*) from care_bill", Integer.class));
    }

    @Test
    void billingFailureRollsBackServiceCompletion() throws Exception
    {
        long id = due();
        db.update("insert into care_bill(order_id, amount) values (?,1)", id);
        employee(LIST, COMPLETE);
        complete(id, "模拟失败").andExpect(jsonPath("$.code").value(500))
            .andExpect(jsonPath("$.msg").value("服务暂时不可用，请稍后重试。若问题持续，请联系管理员。"));
        var row = db.queryForMap("select * from care_order");
        assertEquals(0, row.get("status"));
        assertNull(row.get("completed_at"));
        assertNull(row.get("service_note"));
    }
}
