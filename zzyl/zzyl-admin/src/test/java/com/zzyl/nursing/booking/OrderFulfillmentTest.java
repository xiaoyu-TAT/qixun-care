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

    private static final String START = "nursing:order:start";
    private static final String ABORT = "nursing:order:abort";

    private ResultActions start(long id) throws Exception
    {
        return mvc.perform(put(ADMIN + "/" + id + "/start").param("startedBy", "99"));
    }

    private ResultActions abort(long id, String reason) throws Exception
    {
        return mvc.perform(put(ADMIN + "/" + id + "/abort").contentType("application/json")
            .content(JSON.writeValueAsString(Map.of("reason", reason, "abortedBy", 99))));
    }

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
        start(id).andExpect(jsonPath("$.code").value(403));
        complete(id, "测试记录").andExpect(jsonPath("$.code").value(403));
        employee(START);
        start(id).andExpect(jsonPath("$.code").value(403));
        employee(COMPLETE);
        complete(id, "测试记录").andExpect(jsonPath("$.code").value(403));
        employee(LIST, START, COMPLETE);
        start(id).andExpect(jsonPath("$.code").value(409));
        complete(id, " ").andExpect(jsonPath("$.code").value(400));
        complete(id, "测试记录").andExpect(jsonPath("$.code").value(409));
        db.update("update care_order set service_time=?", LocalDateTime.now(ZONE).minusMinutes(1));
        db.update("delete from family_watch_link");
        start(id).andExpect(jsonPath("$.code").value(409));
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
        employee(LIST, START);
        start(id).andExpect(jsonPath("$.code").value(200));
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
    void cancellationAndStartCompeteForSameTransition() throws Exception
    {
        long id = due();
        AtomicInteger side = new AtomicInteger();
        assertEquals(1, compete(2, () -> {
            ResultActions result;
            if (side.getAndIncrement() == 0)
            {
                employee(LIST, START);
                result = start(id);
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
        var row = db.queryForMap("select * from care_order");
        assertTrue(row.get("status").equals(2) || row.get("status").equals(3));
        boolean started = row.get("status").equals(3);
        assertEquals(started, row.get("started_by") != null);
        assertEquals(started, row.get("started_at") != null);
        assertEquals(!started, row.get("cancel_time") != null);
        assertEquals(0, db.queryForObject("select count(*) from care_bill", Integer.class));
    }

    @Test
    void billingFailureRollsBackServiceCompletion() throws Exception
    {
        long id = due();
        db.update("insert into care_bill(order_id, amount) values (?,1)", id);
        employee(LIST, START, COMPLETE);
        start(id).andExpect(jsonPath("$.code").value(200));
        complete(id, "模拟失败").andExpect(jsonPath("$.code").value(500))
            .andExpect(jsonPath("$.msg").value("服务暂时不可用，请稍后重试。若问题持续，请联系管理员。"));
        var row = db.queryForMap("select * from care_order");
        assertEquals(3, row.get("status"));
        assertNull(row.get("completed_at"));
        assertNull(row.get("service_note"));
    }

    @Test
    void legacyPendingMustStartBeforeCompletionAndOnlyStarterCanComplete() throws Exception
    {
        long id = due();
        employee(LIST, START, COMPLETE, ABORT, "nursing:order:cancel");
        mvc.perform(get(ADMIN + "/list")).andExpect(jsonPath("$.rows[0].canStart").value(true))
            .andExpect(jsonPath("$.rows[0].canComplete").value(false));
        complete(id, "跳过开始").andExpect(jsonPath("$.code").value(409));
        abort(id, "尚未开始").andExpect(jsonPath("$.code").value(409));
        start(id).andExpect(jsonPath("$.code").value(200));
        start(id).andExpect(jsonPath("$.code").value(409));
        complete(id, "　").andExpect(jsonPath("$.code").value(400));
        mvc.perform(put(ADMIN + "/" + id + "/cancel")).andExpect(jsonPath("$.code").value(409));
        mvc.perform(get(ADMIN + "/list").param("status","3"))
            .andExpect(jsonPath("$.rows[0].startedBy").value(7))
            .andExpect(jsonPath("$.rows[0].startedAt").isString())
            .andExpect(jsonPath("$.rows[0].canComplete").value(true));
        employeeAs(8, LIST, COMPLETE);
        mvc.perform(get(ADMIN + "/list")).andExpect(jsonPath("$.rows[0].canComplete").value(false));
        complete(id, "代完成").andExpect(jsonPath("$.code").value(409));
        member(1);
        mvc.perform(get(ORDERS + "/" + id)).andExpect(jsonPath("$.data.status").value(3))
            .andExpect(jsonPath("$.data.startedAt").isString()).andExpect(jsonPath("$.data.startedBy").doesNotExist());
        mvc.perform(post(ORDERS + "/" + id + "/cancel")).andExpect(jsonPath("$.code").value(409));
        assertEquals(0, db.queryForObject("select count(*) from care_bill", Integer.class));
    }

    @Test
    void unbindingBlocksCompletionButAuthorizedStaffCanAbortOnceWithReason() throws Exception
    {
        long id = due();
        employee(LIST, START, COMPLETE);
        start(id).andExpect(jsonPath("$.code").value(200));
        db.update("delete from family_watch_link");
        complete(id, "继续服务").andExpect(jsonPath("$.code").value(409));
        abort(id, "授权失效").andExpect(jsonPath("$.code").value(403));
        employeeAs(8, LIST, ABORT);
        abort(id, " ").andExpect(jsonPath("$.code").value(400));
        abort(id, "　").andExpect(jsonPath("$.code").value(400));
        abort(id, "长".repeat(201)).andExpect(jsonPath("$.code").value(400));
        abort(id, " 原关联已失效 ").andExpect(jsonPath("$.code").value(200));
        abort(id, "覆盖原因").andExpect(jsonPath("$.code").value(409));
        var row = db.queryForMap("select * from care_order");
        assertEquals(4, row.get("status"));
        assertEquals(7L, row.get("started_by"));
        assertEquals(8L, row.get("aborted_by"));
        assertNotNull(row.get("aborted_at"));
        assertEquals("原关联已失效", row.get("abort_reason"));
        assertNull(row.get("completed_at"));
        assertEquals(0, db.queryForObject("select count(*) from care_bill", Integer.class));
        member(1);
        mvc.perform(get(ORDERS + "/order/page").param("status", "4"))
            .andExpect(jsonPath("$.data.rows[0].elderName").value("关联已失效"))
            .andExpect(jsonPath("$.data.rows[0].abortReason").doesNotExist())
            .andExpect(jsonPath("$.data.rows[0].abortedBy").doesNotExist());
    }

    @Test
    void competingStartsKeepExactlyOneServiceEmployeeAndTheirStartTime() throws Exception
    {
        long id = due();
        AtomicInteger next = new AtomicInteger(10);
        AtomicInteger winner = new AtomicInteger();
        assertEquals(1, compete(6, () -> {
            int user = next.incrementAndGet();
            employeeAs(user, LIST, START);
            int code = response(start(id)).get("code").asInt();
            assertTrue(code == 200 || code == 409);
            if (code == 200) winner.set(user);
            return code == 200 ? 1 : 0;
        }));
        var saved = db.queryForMap("select * from care_order");
        assertEquals((long) winner.get(), saved.get("started_by"));
        assertEquals(3, saved.get("status"));
        assertNotNull(saved.get("started_at"));
        employee(LIST, START);
        start(id).andExpect(jsonPath("$.code").value(409));
        assertEquals(saved.get("started_at"), db.queryForMap("select started_at from care_order").get("started_at"));
    }

    @Test
    void completionAndAbortAreMutuallyExclusive() throws Exception
    {
        long id = due();
        employee(LIST, START);
        start(id).andExpect(jsonPath("$.code").value(200));
        AtomicInteger side = new AtomicInteger();
        assertEquals(1, compete(2, () -> {
            employee(LIST, COMPLETE, ABORT);
            int code = response(side.getAndIncrement() == 0 ? complete(id, "已完成") : abort(id, "服务中断"))
                .get("code").asInt();
            assertTrue(code == 200 || code == 409);
            return code == 200 ? 1 : 0;
        }));
        var row = db.queryForMap("select * from care_order");
        boolean done = row.get("status").equals(1);
        assertTrue(done || row.get("status").equals(4));
        assertEquals(done, row.get("completed_at") != null);
        assertEquals(!done, row.get("aborted_at") != null);
        assertEquals(done ? 1 : 0, db.queryForObject("select count(*) from care_bill", Integer.class));
        member(1);
        mvc.perform(get(ORDERS + "/" + id)).andExpect(jsonPath(done ? "$.data.serviceNote" : "$.data.abortReason")
            .value(done ? "已完成" : "服务中断"));
    }
}
