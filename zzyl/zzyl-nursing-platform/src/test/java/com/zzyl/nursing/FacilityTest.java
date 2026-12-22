package com.zzyl.nursing;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import org.junit.jupiter.api.Test;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.cache.NursingLookupCache;
import com.zzyl.nursing.domain.Bed;
import com.zzyl.nursing.domain.Room;
import com.zzyl.nursing.domain.RoomType;
import com.zzyl.nursing.mapper.FacilityMapper;
import com.zzyl.nursing.service.FacilityService;

class FacilityTest
{
    private final FacilityMapper mapper = mock(FacilityMapper.class);
    private final FacilityService service = new FacilityService(mapper, mock(NursingLookupCache.class));

    @Test
    void rejectUnknownBedStatus()
    {
        assertThrows(ServiceException.class, () -> service.bedTree(2));
        verifyNoInteractions(mapper);
    }

    @Test
    void cannotShrinkBelowExistingBeds()
    {
        RoomType type = new RoomType();
        type.setId(1L);
        type.setBedCount(1);
        when(mapper.lockType(1L)).thenReturn(type);
        when(mapper.maxBeds(1L)).thenReturn(2);
        assertThrows(ServiceException.class, () -> service.saveType(type, true));
        verify(mapper, never()).updateType(type);
    }

    @Test
    void cannotAddToFullRoom()
    {
        Room room = new Room();
        room.setId(7L);
        room.setBedCount(1);
        room.setTypeStatus(1);
        Bed bed = new Bed();
        bed.setRoomId(7L);
        when(mapper.lockRoom(7L)).thenReturn(room);
        when(mapper.beds(7L)).thenReturn(List.of(new Bed()));
        assertThrows(ServiceException.class, () -> service.saveBed(bed, false));
        verify(mapper, never()).insertBed(bed);
    }

    @Test
    void occupiedBedCannotBeRemoved()
    {
        when(mapper.deleteBed(7L)).thenReturn(0);
        assertThrows(ServiceException.class, () -> service.deleteBed(7L));
    }
}
