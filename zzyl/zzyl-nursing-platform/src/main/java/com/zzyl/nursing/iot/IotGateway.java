package com.zzyl.nursing.iot;

import java.util.List;
import java.util.Map;

/**
 * 仅在此边界内处理华为云 SDK 对象和凭证。
 *
 * @author zzyl
 */
public interface IotGateway
{
    /**
     * 分页读取当前 IoTDA 应用下的全部产品。
     *
     * @return 可供设备接入的产品目录
     */
    List<Product> products();

    /**
     * 查询产品模型中各服务定义的属性及其取值约束。
     *
     * @param productKey 云端产品编号
     * @return 按服务组织的属性定义
     */
    List<Map<String, Object>> model(String productKey);

    /**
     * 使用本地生成的设备 ID 在云端注册新设备。
     *
     * @param device 已确定所属产品、标识码和名称的设备
     * @return 云端设备 ID 和仅在注册时返回的密钥
     */
    Registration register(Device device);

    /**
     * 查询云端设备，用于核对导入设备的身份或刷新设备状态。
     *
     * @param iotId 云端设备 ID
     * @return 所属产品、标识码、连接状态和最近活动时间
     */
    CloudDevice describe(String iotId);

    /**
     * 将平台托管设备的新名称同步到云端。
     *
     * @param iotId 云端设备 ID
     * @param name 修改后的设备名称
     */
    void rename(String iotId, String name);

    /**
     * 删除平台托管的云端设备，导入设备解除本地绑定时不调用此方法。
     *
     * @param iotId 云端设备 ID
     */
    void delete(String iotId);

    /**
     * 读取设备影子中带上报时间的属性，由调用方按绑定时间筛选。
     *
     * @param iotId 云端设备 ID
     * @return 各服务已上报的属性值和上报时间
     */
    List<PropertyReading> shadow(String iotId);

    /**
     * 按门禁配置下发开门指令并检查设备回执。
     *
     * @param iotId 云端门禁设备 ID
     * @return 设备回执是否确认开门成功
     */
    boolean open(String iotId);
}
