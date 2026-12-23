package com.zzyl.nursing.iot.mapper;

import com.zzyl.nursing.iot.*;
import java.util.List;
import org.apache.ibatis.annotations.Param;

public interface DeviceDataMapper
{
    void insertBatch(@Param("device") Device device, @Param("items") List<PropertyReading> items);
    List<DeviceData> list(DataQuery query);
    List<PropertyReading> series(DataQuery query);
}
