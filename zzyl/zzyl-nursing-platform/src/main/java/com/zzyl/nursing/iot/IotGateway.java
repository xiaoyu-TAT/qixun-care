package com.zzyl.nursing.iot;

import java.util.List;
import java.util.Map;

/** 仅在此边界内处理华为云 SDK 对象和凭证。 */
public interface IotGateway
{
    List<Product> products();
    List<Map<String, Object>> model(String productKey);
    Registration register(Device device);
    CloudDevice describe(String iotId);
    void rename(String iotId, String name);
    void delete(String iotId);
    List<PropertyReading> shadow(String iotId);
    boolean open(String iotId);
}
