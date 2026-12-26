package com.zzyl.nursing.care;

import com.zzyl.common.exception.ServiceException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static com.zzyl.nursing.care.CareFixture.NOW;
import static org.junit.jupiter.api.Assertions.*;

class CareAssignmentTest
{
    private CareFixture fixture;
    private CareOperations service;

    @BeforeEach
    void setup() throws Exception
    {
        fixture = new CareFixture();
        fixture.transaction(() -> new CarePlanner(fixture.mapper, 60).generate(100L, NOW));
        service = new CareOperations(fixture.mapper);
    }

    private boolean assign(int version, long nurse)
    {
        var form = new CareRequest.Assignment();
        form.setVersion(version);
        form.setUserId(nurse);
        form.setSaveDuty(true);
        return fixture.transaction(() -> {
            service.assign(1L, 15L, form, NOW);
            return true;
        });
    }

    @Test
    void changingOwnerKeepsAuditAndIgnoresStalePages()
    {
        assign(0, 7L);
        assertThrows(ServiceException.class, () -> assign(0, 8L));
        assign(1, 8L);
        assertEquals(8L, fixture.db.queryForObject("select user_id from care_duty", Long.class));
        assertEquals(8L, fixture.db.queryForObject("select assignee_id from care_task where id=1", Long.class));
        assertEquals(java.util.List.of(7L, 8L), fixture.db.queryForList(
            "select to_user_id from care_transfer where operator_id=15 order by id", Long.class));
        assertEquals(7L, fixture.db.queryForObject("select from_user_id from care_transfer where to_user_id=8", Long.class));
    }

    @Test
    void unavailableNursesOrDepartedResidentsCannotBeAssigned()
    {
        assertThrows(ServiceException.class, () -> assign(0, 9L));
        assertThrows(ServiceException.class, () -> assign(0, 10L));
        fixture.db.update("update check_in set status=1");
        assertThrows(ServiceException.class, () -> assign(0, 8L));
        assertEquals(0, fixture.db.queryForObject("select count(*) from care_transfer", Integer.class));
    }

    @Test
    void concurrentAssignmentsChangeOneTaskOnce() throws Exception
    {
        var results = CareFixture.concurrent(8, () -> {
            try { return assign(0, 7L); }
            catch (ServiceException conflict) { return false; }
        });
        assertEquals(1, results.stream().filter(Boolean::booleanValue).count());
        assertEquals(1, fixture.db.queryForObject("select count(*) from care_transfer", Integer.class));
    }

    @Test
    void auditInsertFailureRollsBackOwnerAndDuty()
    {
        fixture.db.execute("alter table care_transfer add constraint reject_test check (operator_id <> 15)");
        assertThrows(RuntimeException.class, () -> assign(0, 7L));
        assertEquals(0, fixture.db.queryForObject("select count(assignee_id) from care_task", Integer.class));
        assertEquals(0, fixture.db.queryForObject("select count(*) from care_duty", Integer.class));
    }
}
