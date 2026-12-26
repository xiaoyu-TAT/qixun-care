package com.zzyl.nursing.care;

import com.zzyl.common.exception.ServiceException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static com.zzyl.nursing.care.CareFixture.NOW;
import static org.junit.jupiter.api.Assertions.*;

class CareExecutionTest
{
    private CareFixture fixture;
    private CareOperations service;

    @BeforeEach
    void setup() throws Exception
    {
        fixture = new CareFixture();
        fixture.mapper.saveDuty(100L, 0, 7L, 1L, NOW);
        fixture.mapper.saveDuty(100L, 2, 7L, 1L, NOW);
        fixture.transaction(() -> new CarePlanner(fixture.mapper, 60).generate(100L, NOW));
        service = new CareOperations(fixture.mapper);
    }

    private boolean execute(long id, long actor, boolean abnormal, String note)
    {
        var form = new CareRequest.Execution();
        form.setVersion(0);
        form.setAbnormal(abnormal);
        form.setNote(note);
        return fixture.transaction(() -> {
            service.execute(id, actor, form, NOW);
            return true;
        });
    }

    @Test
    void concurrentCompletionCommitsOneResultAndRejectsSubsequentChanges() throws Exception
    {
        var results = CareFixture.concurrent(8, () -> {
            try { return execute(1L, 7L, false, "  已按计划完成  "); }
            catch (ServiceException e) { return false; }
        });
        assertEquals(1, results.stream().filter(Boolean::booleanValue).count());
        assertEquals(1, fixture.db.queryForObject("select count(*) from care_task where status=1 and executor_id=7 "
            + "and executed_at=? and note='已按计划完成'", Integer.class, NOW));
        assertThrows(ServiceException.class, () -> execute(1L, 7L, true, "迟到回包"));
    }

    @Test
    void noSubstitutionOrPrematureCompletionOrExecutionAfterRevocation()
    {
        assertEquals(403, assertThrows(ServiceException.class, () -> execute(1L, 8L, false, null)).getCode());
        assertThrows(ServiceException.class, () -> execute(2L, 7L, false, null));
        fixture.db.update("update sys_user set status=1 where user_id=7");
        assertThrows(ServiceException.class, () -> execute(1L, 7L, false, null));
        fixture.db.update("update sys_user set status=0 where user_id=7");
        fixture.db.update("update check_in set status=1");
        assertThrows(ServiceException.class, () -> execute(1L, 7L, false, null));
        assertEquals(2, fixture.db.queryForObject("select count(*) from care_task where status=0", Integer.class));
    }

    @Test
    void exceptionRequiresAnInternalNote()
    {
        assertThrows(ServiceException.class, () -> execute(1L, 7L, true, "  "));
        assertTrue(execute(1L, 7L, true, "合成异常说明"));
        assertEquals(2, fixture.db.queryForObject("select status from care_task where id=1", Integer.class));
    }
}
