package com.zzyl.nursing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import com.zzyl.nursing.mapper.DashboardMapper;
import com.zzyl.nursing.service.DashboardService;

class DashboardTest
{
    private final DashboardMapper mapper = mock(DashboardMapper.class);
    private final DashboardService service = new DashboardService(mapper);

    @Test
    void floorStaffOnlySeeAggregateBedData()
    {
        Map<String, Object> data = service.overview(Set.of("elder:floor:list"));
        assertEquals(Set.of("today", "floors"), data.keySet());
        verify(mapper).floors();
        verifyNoMoreInteractions(mapper);
    }

    @Test
    void levelPermissionDoesNotIncludeResidentStatistics()
    {
        Map<String, Object> data = service.overview(Set.of("nursing:level:list"));
        assertEquals(Set.of("today", "nursingLevels"), data.keySet());
        verify(mapper).activeLevels();
        verifyNoMoreInteractions(mapper);
    }
}
