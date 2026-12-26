package com.zzyl.nursing.care;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static com.zzyl.nursing.care.CareFixture.NOW;
import static org.junit.jupiter.api.Assertions.*;

class CareRosterTest
{
    private CareFixture fixture;

    @BeforeEach
    void setup() throws Exception
    {
        fixture = new CareFixture();
    }

    @Test
    void candidateListSuggestsAssignedNursesButNeverReusesOldStayOwnership()
    {
        var nurses = fixture.mapper.nurses(100L);
        assertEquals(2, nurses.size());
        assertEquals(8L, nurses.get(0).getId());
        assertTrue(nurses.get(0).isRecommended());
        assertEquals(7L, nurses.get(1).getId());
        assertFalse(nurses.get(1).isRecommended());
        fixture.db.update("insert into check_in(id) values (99)");
        fixture.mapper.saveDuty(99L, 0, 7L, 1L, NOW);
        generate();
        assertEquals(0, fixture.db.queryForObject("select count(assignee_id) from care_task", Integer.class));
    }

    @Test
    void shiftsKeepDifferentOwnersAndAnAuditRecordEvenAfterChangingDefault()
    {
        fixture.mapper.saveDuty(100L, 0, 7L, 1L, NOW);
        fixture.mapper.saveDuty(100L, 2, 8L, 1L, NOW);
        generate();
        fixture.mapper.saveDuty(100L, 0, 8L, 1L, NOW);
        generate();
        assertEquals(java.util.List.of(7L, 8L),
            fixture.db.queryForList("select assignee_id from care_task order by scheduled_at", Long.class));
        assertEquals(2, fixture.db.queryForObject("select count(*) from care_transfer where kind=2 "
            + "and confirmed_at is not null and operator_id=1", Integer.class));
    }

    @Test
    void revokedExecutionPermissionPreventsAutomaticAssignment()
    {
        fixture.mapper.saveDuty(100L, 0, 7L, 1L, NOW);
        fixture.db.update("update sys_menu set status=1 where perms='nursing:care:execute'");
        generate();
        assertTrue(fixture.mapper.nurses(100L).isEmpty());
        assertEquals(0, fixture.db.queryForObject("select count(assignee_id) from care_task", Integer.class));
    }

    private void generate()
    {
        fixture.transaction(() -> new CarePlanner(fixture.mapper, 60).generate(100L, NOW));
    }
}
