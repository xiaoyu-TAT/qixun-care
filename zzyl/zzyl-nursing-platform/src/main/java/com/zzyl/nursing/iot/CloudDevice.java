package com.zzyl.nursing.iot;

import lombok.Getter;
import lombok.Setter;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

/**
 * 云端设备的产品、标识码、连接状态和最近活动时间。
 *
 * @author zzyl
 */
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
