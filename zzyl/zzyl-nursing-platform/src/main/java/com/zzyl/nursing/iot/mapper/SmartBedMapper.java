package com.zzyl.nursing.iot.mapper;

import com.zzyl.nursing.iot.SensorView;
import com.zzyl.nursing.iot.SmartFloor;
import com.zzyl.nursing.iot.SmartRoom;
import java.util.List;
import org.apache.ibatis.annotations.Param;

public interface SmartBedMapper
{
    List<SmartFloor> floors();
    List<SmartRoom> rooms(@Param("floorId") Long floorId);
    List<SensorView> sensors(@Param("floorId") Long floorId);
    List<SensorView> floorSensors();
}
