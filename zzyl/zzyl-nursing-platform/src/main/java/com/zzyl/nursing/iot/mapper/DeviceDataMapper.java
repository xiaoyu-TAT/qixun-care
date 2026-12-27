package com.zzyl.nursing.iot.mapper;

import com.zzyl.nursing.iot.*;
import java.util.List;
import org.apache.ibatis.annotations.Param;

/**
 * 按设备绑定版本保存上报读数，查询历史数据和最新指标。
 *
 * @author zzyl
 */
public interface DeviceDataMapper
{
    /**
     * 按同一设备绑定快照写入一批上报读数，重复记录保留原值。
     *
     * @param device 上报时核实的设备及绑定信息
     * @param items 从本次上报解析出的属性读数
     */
    void insertBatch(@Param("device") Device device, @Param("items") List<PropertyReading> items);

    /**
     * 按设备、绑定、指标和时间条件查询上报历史。
     *
     * @param query 上报记录筛选条件
     * @return 按上报时刻和编号倒序排列的设备数据
     */
    List<DeviceData> list(DataQuery query);

    /**
     * 在设备当前绑定版本内，按服务和指标分别取上报时间最新的读数。
     *
     * @param ids 要查询的设备编号
     * @return 各设备的最新指标快照
     */
    List<DeviceData> latest(@Param("ids") List<Long> ids);

    /**
     * 筛选趋势图所需的服务、属性、读数和上报时间。
     *
     * @param query 设备指标及时间范围等查询条件
     * @return 按上报时刻倒序排列的最近一千条以内的读数
     */
    List<PropertyReading> series(DataQuery query);
}
