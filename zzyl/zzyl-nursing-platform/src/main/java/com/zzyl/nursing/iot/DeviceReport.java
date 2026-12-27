package com.zzyl.nursing.iot;

import java.util.List;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 同一设备一次上报中解析出的各服务属性读数。
 *
 * @author zzyl
 */
@Getter
@RequiredArgsConstructor
public class DeviceReport
{
    private final String iotId;
    private final String productKey;
    private final List<PropertyReading> values;
}
