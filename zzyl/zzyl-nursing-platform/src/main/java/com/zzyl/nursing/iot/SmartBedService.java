package com.zzyl.nursing.iot;

import com.zzyl.nursing.iot.mapper.SmartBedMapper;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

/**
 * 按楼层、房间、床位和在住老人关联设备，过滤前一位住户的读数。
 *
 * @author zzyl
 */
@Service
@RequiredArgsConstructor
public class SmartBedService
{
    private final SmartBedMapper mapper;
    private final LatestReadings latest;

    public List<SmartFloor> floors()
    {
        List<SmartFloor> floors = mapper.floors();
        List<SensorView> devices = mapper.floorSensors();
        latest.fill(devices);
        Map<Long, List<SensorView>> byFloor = devices.stream().collect(Collectors.groupingBy(SensorView::getBindingLocation));
        floors.forEach(f -> f.setDeviceVos(byFloor.getOrDefault(f.getId(), List.of())));
        return floors;
    }

    public List<SmartRoom> rooms(Long floorId)
    {
        List<SmartRoom> rooms = mapper.rooms(floorId);
        List<SensorView> devices = mapper.sensors(floorId);
        latest.fill(devices);

        // 房间、床位、老人编号可能相同，按接入层级分别关联。
        int bedCount = rooms.stream().mapToInt(room -> room.getBedVoList().size()).sum();
        Map<Long, SmartRoom> roomIndex = CollectionUtils.newHashMap(rooms.size());
        Map<Long, SmartBed> bedIndex = CollectionUtils.newHashMap(bedCount);
        Map<Long, SmartBed> residentIndex = CollectionUtils.newHashMap(bedCount);
        for (SmartRoom room : rooms)
        {
            roomIndex.put(room.getId(), room);
            for (SmartBed bed : room.getBedVoList())
            {
                bedIndex.put(bed.getId(), bed);
                if (bed.getElderId() != null)
                {
                    residentIndex.put(bed.getElderId(), bed);
                }
            }
        }

        for (SensorView sensor : devices)
        {
            Long location = sensor.getBindingLocation();
            int type = sensor.getPhysicalLocationType();
            if (type == Binding.ROOM)
            {
                SmartRoom room = roomIndex.get(location);
                if (room != null)
                {
                    room.getDeviceVos().add(sensor);
                }
                continue;
            }
            boolean wearable = type == Binding.RESIDENT;
            SmartBed bed = wearable ? residentIndex.get(location) : bedIndex.get(location);
            if (bed == null)
            {
                continue;
            }
            var since = bed.readingsFrom(wearable);
            // 空床、预留和到期待办仍展示设备，但不展示上一位住户的读数。
            if (bed.getElderId() == null)
            {
                sensor.setDeviceDataVos(List.of());
            }
            else if (since != null)
            {
                sensor.setDeviceDataVos(sensor.getDeviceDataVos().stream()
                    .filter(d -> !d.getAlarmTime().isBefore(since)).collect(Collectors.toList()));
            }
            bed.getDeviceVos().add(sensor);
        }
        return rooms.stream().filter(room -> !room.getDeviceVos().isEmpty()
            || room.getBedVoList().stream().anyMatch(bed -> !bed.getDeviceVos().isEmpty())).collect(Collectors.toList());
    }
}
