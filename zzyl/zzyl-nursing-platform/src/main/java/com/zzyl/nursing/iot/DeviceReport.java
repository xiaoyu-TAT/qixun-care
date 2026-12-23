package com.zzyl.nursing.iot;

import java.util.List;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public class DeviceReport
{
    private final String iotId;
    private final String productKey;
    private final List<PropertyReading> values;
}
