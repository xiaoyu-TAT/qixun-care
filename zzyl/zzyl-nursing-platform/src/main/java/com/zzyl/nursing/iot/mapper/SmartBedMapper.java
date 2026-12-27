package com.zzyl.nursing.iot.mapper;

import com.zzyl.nursing.iot.SensorView;
import com.zzyl.nursing.iot.SmartFloor;
import com.zzyl.nursing.iot.SmartRoom;
import java.util.List;
import org.apache.ibatis.annotations.Param;

/**
 * 按楼层和房间组织智能床位看板所需的床位、设备及报警状态。
 *
 * @author zzyl
 */
public interface SmartBedMapper
{
    /**
     * 根据固定设备位置和在住老人所在床位确定看板可选楼层。
     *
     * @return 按楼层编码和编号排序的去重楼层
     */
    List<SmartFloor> floors();

    /**
     * 查询楼层房间及床位，核实入住与合同后补充老人和换床时间。
     *
     * @param floorId 楼层编号
     * @return 按房间归集的床位和当前入住信息
     */
    List<SmartRoom> rooms(@Param("floorId") Long floorId);

    /**
     * 按房间归属查询楼层内的固定和随身设备，并判定当前绑定的报警状态。
     *
     * @param floorId 楼层编号
     * @return 带绑定信息和报警标记的设备列表
     */
    List<SensorView> sensors(@Param("floorId") Long floorId);

    /**
     * 查询直接绑定到楼层的设备及当前报警状态。
     *
     * @return 按设备编号排序的楼层设备列表
     */
    List<SensorView> floorSensors();
}
