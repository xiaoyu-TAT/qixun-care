package com.zzyl.nursing.iot;

import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

@Getter
@Setter
@com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
public class DeviceData
{
    private Long id;
    private Long deviceId;
    private Integer bindingVersion;
    private String iotId;
    private String deviceName;
    private String productKey;
    private String productName;
    private String serviceId;
    private String functionId;
    private String accessLocation;
    private Integer locationType;
    private Integer physicalLocationType;
    private Long bindingLocation;
    private String deviceDescription;
    private String dataValue;
    private LocalDateTime alarmTime;
    private LocalDateTime createTime;
}
