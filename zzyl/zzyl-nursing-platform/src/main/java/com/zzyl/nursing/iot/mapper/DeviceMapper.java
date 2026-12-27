package com.zzyl.nursing.iot.mapper;

import com.zzyl.nursing.iot.Binding;
import com.zzyl.nursing.iot.CommandRecord;
import com.zzyl.nursing.iot.Device;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Param;

/**
 * 管理设备档案、位置绑定和门禁指令记录。
 *
 * @author zzyl
 */
public interface DeviceMapper
{
    /**
     * 按可选条件筛选已登记的设备及其绑定信息。
     *
     * @param name 设备名称关键字
     * @param productKey 产品标识
     * @param locationType 设备位置类型
     * @return 按本地编号倒序排列的设备
     */
    List<Device> list(@Param("deviceName") String name, @Param("productKey") String productKey,
                      @Param("locationType") Integer locationType);

    /**
     * 通过物联网平台设备标识查找本地档案。
     *
     * @param iotId 平台设备标识
     * @return 已登记的设备，不存在时为空
     */
    Device find(@Param("iotId") String iotId);

    /**
     * 按本地编号锁定设备，读取当前绑定位置及版本。
     *
     * @param id 本地设备编号
     * @return 锁定的设备，已移除时为空
     */
    Device lockById(@Param("id") Long id);

    /**
     * 按平台标识锁定设备并读取当前绑定快照。
     *
     * @param iotId 平台设备标识
     * @return 锁定的设备，未登记时为空
     */
    Device lockByIotId(@Param("iotId") String iotId);

    /**
     * 查询设备可以绑定的在住老人或设施位置。
     *
     * @param type 随身、楼层、房间或床位对应的位置类型
     * @return 带展示名称和层级路径的绑定选项
     */
    List<Binding> bindings(@Param("type") int type);

    /**
     * 按绑定类型锁定目标，随身设备需同时核实老人在住。
     *
     * @param type 绑定目标类型
     * @param id 对应老人或设施的编号
     * @return 锁定后的绑定目标，不存在或已失效时为空
     */
    Binding lockLocation(@Param("type") int type, @Param("id") Long id);

    /**
     * 排除设备自身后，检查名称、标识码和同产品绑定位置是否冲突。
     *
     * @param device 拟登记或修改的设备
     * @return 命中的冲突类别，无冲突时为空
     */
    String conflict(Device device);

    /**
     * 保存设备档案并记录初次绑定时间。
     *
     * @param device 待登记的设备和绑定信息
     * @return 新增的设备数
     */
    int insert(Device device);

    /**
     * 更新设备资料，仅在重新绑定时重置绑定时间并递增绑定版本。
     *
     * @param device 包含本地编号和改绑标记的设备
     * @return 实际更新的设备数
     */
    int update(Device device);

    /**
     * 按平台标识移除本地设备档案。
     *
     * @param iotId 平台设备标识
     * @return 实际移除的设备数
     */
    int delete(@Param("iotId") String iotId);

    /**
     * 记录门禁设备的开门操作及执行结果。
     *
     * @param iotId 门禁设备的平台标识
     * @param success 开门指令是否成功
     * @param user 操作人名称
     */
    void recordCommand(@Param("iotId") String iotId, @Param("success") boolean success, @Param("user") String user);

    /**
     * 查询指定门禁设备从给定时刻起的指令记录。
     *
     * @param iotId 门禁设备的平台标识
     * @param since 最早纳入查询的指令创建时间
     * @return 按创建时间和编号倒序排列的指令记录
     */
    List<CommandRecord> commands(@Param("iotId") String iotId, @Param("since") LocalDateTime since);
}
