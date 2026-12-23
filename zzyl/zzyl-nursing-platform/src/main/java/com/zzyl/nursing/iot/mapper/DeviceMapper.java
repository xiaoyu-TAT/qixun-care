package com.zzyl.nursing.iot.mapper;

import com.zzyl.nursing.iot.Binding;
import com.zzyl.nursing.iot.CommandRecord;
import com.zzyl.nursing.iot.Device;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Param;

public interface DeviceMapper
{
    List<Device> list(@Param("deviceName") String name, @Param("productKey") String productKey,
                      @Param("locationType") Integer locationType);
    Device find(@Param("iotId") String iotId);
    Device lockById(@Param("id") Long id);
    Device lockByIotId(@Param("iotId") String iotId);
    List<Binding> bindings(@Param("type") int type);
    Binding lockLocation(@Param("type") int type, @Param("id") Long id);
    String conflict(Device device);
    int insert(Device device);
    int update(Device device);
    int delete(@Param("iotId") String iotId);
    void recordCommand(@Param("iotId") String iotId, @Param("success") boolean success, @Param("user") String user);
    List<CommandRecord> commands(@Param("iotId") String iotId, @Param("since") LocalDateTime since);
}
