package com.zzyl.nursing.iot;

import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 智能床位页面展示的设备、报警状态和最新属性读数。
 *
 * @author zzyl
 */
@Getter
@Setter
public class SensorView
{
    private Long id;
    private Integer bindingVersion;
    private String deviceName;
    private boolean alerting;
    @com.fasterxml.jackson.annotation.JsonIgnore
    private boolean managed;
    private String iotId;
    private String productName;
    private String productKey;
    private Integer locationType;
    private Integer physicalLocationType;
    private Long bindingLocation;
    private List<DeviceData> deviceDataVos = new ArrayList<>();

    public boolean isOfflineSample()
    {
        return Device.isOfflineBand(productKey, iotId, managed);
    }
}
