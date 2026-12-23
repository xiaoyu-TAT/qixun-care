package com.zzyl.nursing.iot;

import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.iot.mapper.MemberHealthMapper;
import com.zzyl.nursing.mapper.FamilyMemberMapper;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MemberHealthServiceTest
{
    private final MemberHealthMapper mapper = mock(MemberHealthMapper.class);
    private final FamilyMemberMapper members = mock(FamilyMemberMapper.class);
    private final MemberHealthService service = new MemberHealthService(mapper, members);
    private final long start = LocalDate.of(2026, 3, 1).atStartOfDay(IotTime.ZONE).toInstant().toEpochMilli();

    @Test
    void distinguishesMissingPhoneFromContractMismatch()
    {
        FamilyBinding form = new FamilyBinding();
        ServiceException unbound = assertThrows(ServiceException.class, () -> service.bind(7L, form));
        assertTrue(unbound.getMessage().contains("请先绑定"));
        when(members.hasPhone(7L)).thenReturn(true);
        ServiceException mismatch = assertThrows(ServiceException.class, () -> service.bind(7L, form));
        assertTrue(mismatch.getMessage().contains("未匹配"));
    }

    @Test
    void unrelatedMembersCannotReadTheWatchOrItsReports()
    {
        ServiceException ex = assertThrows(ServiceException.class, () -> service.properties(9L, "watch"));
        assertEquals(403, ex.getCode());
        assertThrows(ServiceException.class, () -> service.series(9L, "watch", "HeartRate", start, start + 86399999L, false));
        verify(mapper, never()).properties(any());
        verify(mapper, never()).statistics(any(), anyString(), any(), any(), anyBoolean());
    }

    @Test
    void keepsMissingHoursAndDaysEmptyRatherThanReportingZero()
    {
        HealthScope scope = new HealthScope();
        when(mapper.scope(7L, "watch")).thenReturn(scope);
        when(mapper.statistics(eq(scope), eq("HeartRate"), any(), any(), anyBoolean())).thenReturn(
            List.of(new HealthPoint(3, 72.5)));
        List<HealthPoint> day = service.series(7L, "watch", "HeartRate", start, start + 86399999L, false);
        assertEquals(24, day.size());
        assertNull(day.get(0).getDataValue());
        assertEquals(72.5, day.get(3).getDataValue());
        assertEquals(7, service.series(7L, "watch", "HeartRate", start, start + 604799999L, true).size());
    }

    @Test
    void doesNotAcceptMixedOrUnboundedRanges()
    {
        when(mapper.scope(7L, "watch")).thenReturn(new HealthScope());
        assertThrows(ServiceException.class, () -> service.series(7L, "watch", "HeartRate", start, start - 1, false));
        assertThrows(ServiceException.class, () -> service.series(7L, "watch", "HeartRate", start, start + 604799999L, false));
        assertThrows(ServiceException.class, () -> service.series(7L, "watch", "other", start, start, false));
    }
}
