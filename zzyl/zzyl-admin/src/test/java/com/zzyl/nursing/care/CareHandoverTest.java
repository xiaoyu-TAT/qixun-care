package com.zzyl.nursing.care;

import com.zzyl.common.exception.ServiceException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static com.zzyl.nursing.care.CareFixture.NOW;
import static org.junit.jupiter.api.Assertions.*;

class CareHandoverTest
{
    private CareFixture fixture;
    private CareOperations service;

    @BeforeEach
    void setup() throws Exception
    {
        fixture = new CareFixture();
        fixture.mapper.saveDuty(100L, 0, 7L, 1L, NOW.minusDays(1));
        fixture.transaction(() -> new CarePlanner(fixture.mapper, 60).generate(100L, NOW));
        service = new CareOperations(fixture.mapper);
    }

    private void handover(long actor, long to)
    {
        var request = new CareRequest.Target();
        request.setUserId(to);
        request.setVersion(0);
        fixture.transaction(() -> {
            service.handover(1L, actor, request, NOW);
            return true;
        });
    }

    private boolean accept(long user)
    {
        var request = new CareRequest();
        request.setVersion(1);
        return fixture.transaction(() -> {
            service.confirm(1L, user, request, NOW.plusMinutes(1));
            return true;
        });
    }

    @Test
    void onlyIncomingNurseCanAcceptAndOnlyOnce() throws Exception
    {
        assertThrows(ServiceException.class, () -> handover(8L, 7L));
        assertThrows(ServiceException.class, () -> handover(7L, 7L));
        assertThrows(ServiceException.class, () -> handover(7L, 9L));
        handover(7L, 8L);
        assertEquals(7, owner());
        assertThrows(ServiceException.class, () -> accept(7L));
        var results = CareFixture.concurrent(8, () -> {
            try { return accept(8L); }
            catch (ServiceException expected) { return false; }
        });
        assertEquals(1, results.stream().filter(Boolean::booleanValue).count());
        assertEquals(8, owner());
        assertTrue(service.history(1L, 7L, false, NOW).isEmpty());
        var history = service.history(1L, 8L, false, NOW);
        assertEquals(2, history.size());
        assertEquals("甲", history.get(0).getFromName());
        assertEquals("乙", history.get(0).getToName());
        assertEquals(NOW.plusMinutes(1), history.get(0).getConfirmedAt());
    }

    @Test
    void withdrawingAfterRecipientIsDisabledKeepsOriginalResponsibility()
    {
        handover(7L, 8L);
        fixture.db.update("update sys_user set status=1 where user_id=8");
        assertThrows(ServiceException.class, () -> accept(8L));
        var request = new CareRequest();
        request.setVersion(1);
        fixture.transaction(() -> {
            service.withdraw(1L, 7L, request, NOW);
            return true;
        });
        assertEquals(7, owner());
        assertEquals(NOW, service.history(1L, 7L, false, NOW).get(0).getCancelledAt());
    }

    @Test
    void completingAndAcceptingConcurrentlyCannotTransferACompletedTask() throws Exception
    {
        handover(7L, 8L);
        var calls = new java.util.concurrent.atomic.AtomicInteger();
        var results = CareFixture.concurrent(2, () -> {
            try
            {
                if (calls.incrementAndGet() == 1) return accept(8L);
                var form = new CareRequest.Execution();
                form.setVersion(1);
                form.setAbnormal(false);
                return fixture.transaction(() -> {
                    service.execute(1L, 7L, form, NOW);
                    return true;
                });
            }
            catch (ServiceException expected) { return false; }
        });
        assertEquals(1, results.stream().filter(Boolean::booleanValue).count());
        var last = service.history(1L, 1L, true, NOW).get(0);
        if (owner() == 7)
        {
            assertNotNull(last.getCancelledAt());
            assertEquals(1, fixture.db.queryForObject("select status from care_task where id=1", Integer.class));
        }
        else
        {
            assertNotNull(last.getConfirmedAt());
            assertEquals(0, fixture.db.queryForObject("select status from care_task where id=1", Integer.class));
        }
    }

    private int owner()
    {
        return fixture.db.queryForObject("select assignee_id from care_task where id=1", Integer.class);
    }
}
