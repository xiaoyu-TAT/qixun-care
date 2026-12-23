package com.zzyl.nursing.iot;

import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

@Getter
@Setter
public class Device
{
    private Long id;
    private String iotId;
    private String nodeId;
    private String deviceName;
    private String productKey;
    private String productName;
    private Integer locationType;
    private Integer physicalLocationType;
    private Long bindingLocation;
    private String deviceDescription;
    private String remark;
    private boolean managed;
    private LocalDateTime bindingTime;
    private Integer bindingVersion;
    @com.fasterxml.jackson.annotation.JsonIgnore
    private boolean rebound;
    private String createBy;
    private String updateBy;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private String deviceStatus;
    private String activeTime;
    public int getHaveEntranceGuard()
    {
        return productName != null && productName.contains("门禁") ? 1 : 0;
    }
}
