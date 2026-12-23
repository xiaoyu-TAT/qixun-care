package com.zzyl.nursing.iot;

import lombok.Getter;
import lombok.Setter;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CloudDevice
{
    private String productKey;
    private String nodeId;
    private String deviceStatus;
    private String activeTime;
}
