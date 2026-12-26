package com.zzyl.nursing.iot;

import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.iot.mapper.DeviceDataMapper;
import com.zzyl.nursing.iot.mapper.DeviceMapper;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class DeviceService
{
    private static final Set<String> SAMPLE_METRICS = Set.of("HeartRate", "xueyang", "BodyTemp");
    private final DeviceMapper mapper;
    private final IotGateway cloud;
    private final ProductCatalog catalog;
    private final DeviceDataMapper data;

    public List<Device> list(String name, String product, Integer locationType)
    {
        return mapper.list(name, product, locationType);
    }

    public List<Binding> bindings(int type)
    {
        if (type < -1 || type > 2) throw new ServiceException("请选择老人、楼层、房间或床位。");
        return mapper.bindings(type);
    }

    @Transactional
    public Registration register(DeviceForm form, String user)
    {
        Device device = new Device();
        Product product = catalog.require(form.getProductKey());
        device.setProductKey(product.getProductId());
        device.setProductName(product.getName());
        device.setNodeId(form.getNodeId());
        device.setCreateBy(user);
        bind(device, form);

        // 先在本地事务内取得唯一约束。并发重复请求不会创建第二个云端设备。
        boolean managed = !StringUtils.hasText(form.getIotId());
        device.setManaged(managed);
        device.setIotId(managed ? product.getProductId() + "_" + device.getNodeId() : form.getIotId());
        if (device.getIotId().length() > 128)
        {
            throw new ServiceException("生成的设备 ID 过长，请缩短设备标识码。");
        }
        if (!managed)
        {
            CloudDevice existing = cloud.describe(device.getIotId());
            if (!device.getProductKey().equals(existing.getProductKey()) || !device.getNodeId().equals(existing.getNodeId()))
            {
                throw new ServiceException("云端设备与所选产品或标识码不符，请核对后再绑定。");
            }
        }
        try
        {
            mapper.insert(device);
        }
        catch (DuplicateKeyException e)
        {
            throw duplicate();
        }
        return managed ? cloud.register(device) : new Registration(device.getIotId(), null);
    }

    @Transactional
    public void edit(DeviceForm form, String user)
    {
        if (form.getId() == null) throw new ServiceException("请先选择要修改的设备。");
        Device device = mutable(mapper.lockById(form.getId()));
        if (!device.getProductKey().equals(form.getProductKey()) || !device.getNodeId().equals(form.getNodeId()))
        {
            throw new ServiceException("设备标识码和所属产品无法修改，请重新选择设备。");
        }
        String oldName = device.getDeviceName();
        int oldType = device.getPhysicalLocationType();
        Long oldLocation = device.getBindingLocation();
        bind(device, form);
        device.setRebound(oldType != device.getPhysicalLocationType() || !oldLocation.equals(device.getBindingLocation()));
        device.setUpdateBy(user);
        try
        {
            mapper.update(device);
        }
        catch (DuplicateKeyException e)
        {
            throw duplicate();
        }
        if (!oldName.equals(device.getDeviceName()) && device.isManaged())
        {
            cloud.rename(device.getIotId(), device.getDeviceName());
        }
    }

    private void bind(Device device, DeviceForm form)
    {
        Integer type = form.getPhysicalLocationType();
        if (form.getLocationType() == 0) type = -1;
        else if (type == null || type < 0 || type > 2) throw new ServiceException("请选择楼层、房间或床位。");
        Binding binding = mapper.lockLocation(type, form.getBindingLocation());
        if (binding == null)
        {
            throw new ServiceException(type == -1 ? "该老人当前未入住，请重新选择在住老人。" : "接入位置已变更，请重新选择。");
        }
        device.setDeviceName(form.getDeviceName().trim());
        device.setLocationType(form.getLocationType());
        device.setPhysicalLocationType(type);
        device.setBindingLocation(binding.getId());
        device.setDeviceDescription(binding.getPath());
        device.setRemark(binding.getLabel());
        String conflict = mapper.conflict(device);
        if ("位置".equals(conflict)) throw new ServiceException("该老人或位置已绑定同一产品，请重新选择。");
        if (conflict != null) throw new ServiceException("设备" + conflict + "已存在，请重新填写。");
    }

    @Transactional
    public void remove(String iotId)
    {
        Device device = mutable(mapper.lockByIotId(iotId));
        mapper.delete(iotId);
        // 控制台导入的设备只解除本地绑定，保留原有注册和密钥。
        if (device.isManaged()) cloud.delete(iotId);
    }

    public Device detail(String iotId)
    {
        Device device = require(mapper.find(iotId));
        if (device.isOfflineSample())
        {
            device.setDeviceStatus("SAMPLE");
            device.setActiveTime(null);
            return device;
        }
        CloudDevice current = cloud.describe(iotId);
        device.setDeviceStatus(current.getDeviceStatus());
        device.setActiveTime(current.getActiveTime());
        return device;
    }

    public List<PropertyReading> properties(String iotId)
    {
        Device device = require(mapper.find(iotId));
        if (device.isOfflineSample())
        {
            // 各项单独取最近上报。查询期间若绑定变更，不能把新住户的数据交给旧详情。
            return data.latest(List.of(device.getId())).stream()
                .filter(row -> device.getBindingVersion().equals(row.getBindingVersion()))
                .filter(row -> "watch_services".equals(row.getServiceId()) && SAMPLE_METRICS.contains(row.getFunctionId()))
                .filter(row -> !row.getAlarmTime().isBefore(device.getBindingTime()))
                .map(row -> new PropertyReading(row.getServiceId(), row.getFunctionId(), row.getDataValue(), row.getAlarmTime()))
                .collect(Collectors.toList());
        }
        return cloud.shadow(iotId).stream()
            .filter(value -> !value.getEventTime().isBefore(device.getBindingTime()))
            .collect(Collectors.toList());
    }

    public List<Map<String, Object>> model(String productKey)
    {
        catalog.require(productKey);
        return cloud.model(productKey);
    }

    public boolean open(String iotId, String user)
    {
        Device device = mutable(mapper.find(iotId));
        if (device.getHaveEntranceGuard() != 1) throw new ServiceException("该设备没有门禁功能，请选择门禁设备。");
        boolean success = cloud.open(iotId);
        mapper.recordCommand(iotId, success, user);
        return success;
    }

    public List<CommandRecord> commands(String iotId, int hours)
    {
        if (hours != 1 && hours != 24 && hours != 168) throw new ServiceException("请选择近 1 小时、24 小时或 7 天。");
        return mapper.commands(iotId, LocalDateTime.now().minusHours(hours));
    }

    private Device mutable(Device device)
    {
        if (require(device).isOfflineSample()) throw new ServiceException("离线样例仅供查看，请选择真实设备。");
        return device;
    }

    private Device require(Device device)
    {
        if (device == null) throw new ServiceException("该设备已移除，请刷新列表后重新选择。");
        return device;
    }

    private ServiceException duplicate()
    {
        return new ServiceException("设备信息或绑定位置已被占用，请刷新后重新选择。");
    }
}
