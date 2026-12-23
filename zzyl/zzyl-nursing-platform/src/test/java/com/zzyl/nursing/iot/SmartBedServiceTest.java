package com.zzyl.nursing.iot;

import com.zzyl.nursing.iot.mapper.SmartBedMapper;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SmartBedServiceTest
{
    private final SmartBedMapper mapper = mock(SmartBedMapper.class);
    private final LatestReadings latest = mock(LatestReadings.class);
    private final SmartBedService service = new SmartBedService(mapper, latest);

    @Test
    void combinesFixedAndWearableReadingsWithoutMixingIdsFromDifferentTables()
    {
        SmartRoom room = new SmartRoom();
        room.setId(8L);
        SmartBed bed = new SmartBed();
        bed.setId(8L);
        bed.setElderId(8L);
        room.getBedVoList().add(bed);
        SmartRoom empty = new SmartRoom();
        empty.setId(9L);
        when(mapper.rooms(1L)).thenReturn(new ArrayList<>(List.of(room, empty)));
        SensorView roomSensor = sensor(1, 8L);
        SensorView fixed = sensor(2, 8L);
        SensorView wearable = sensor(-1, 8L);
        List<SensorView> devices = List.of(roomSensor, fixed, wearable);
        when(mapper.sensors(1L)).thenReturn(devices);

        List<SmartRoom> result = service.rooms(1L);
        assertEquals(List.of(room), result);
        assertEquals(List.of(roomSensor), room.getDeviceVos());
        assertEquals(List.of(fixed, wearable), bed.getDeviceVos());
        verify(latest).fill(devices);
    }

    @Test
    void doesNotAssociateAnUnoccupiedBedWithAWearable()
    {
        SmartRoom room = new SmartRoom();
        room.setId(1L);
        SmartBed bed = new SmartBed();
        bed.setId(8L);
        room.getBedVoList().add(bed);
        when(mapper.rooms(2L)).thenReturn(List.of(room));
        when(mapper.sensors(2L)).thenReturn(List.of(sensor(-1, 8L)));
        assertTrue(service.rooms(2L).isEmpty());
        assertTrue(bed.getDeviceVos().isEmpty());
    }

    private SensorView sensor(int type, Long id)
    {
        SensorView device = new SensorView();
        device.setPhysicalLocationType(type);
        device.setBindingLocation(id);
        return device;
    }
}
