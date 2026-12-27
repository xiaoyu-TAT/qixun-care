package com.zzyl.nursing.iot;

import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.iot.mapper.AlertRuleMapper;
import com.zzyl.nursing.iot.mapper.DeviceMapper;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * 按产品物模型校验报警规则，维护规则状态和在住老人的护理员分配。
 *
 * @author zzyl
 */
@Service
@RequiredArgsConstructor
public class AlertRuleService
{
    private static final String RULE_NOT_FOUND = "该规则已删除，请刷新列表后重新选择。";
    private static final String SAMPLE_RULE_READ_ONLY = "离线样例仅供查看，请选择其他报警规则。";
    private static final String METRIC_NOT_FOUND = "所选产品没有此指标，请重新选择。";
    private static final String INVALID_RULE_STATUS = "请重新选择启用状态。";
    private static final String RULE_STATUS_CHANGED = "规则状态已变化，请刷新列表。";
    private static final String RULE_ALREADY_DELETED = "该规则已删除，请刷新列表。";
    private static final String RESIDENT_NOT_CHECKED_IN = "老人当前未入住，请重新选择在住老人。";
    private static final String NURSE_UNAVAILABLE = "所选护理员不可用，请重新选择在职护理员。";

    private static final String ANY_MODULE = "-1";
    private static final String MODEL_PROPERTIES = "properties";
    private static final Set<String> METRIC_TYPES = Set.of("int", "long", "float", "double", "decimal", "boolean");

    private final AlertRuleMapper rules;
    private final DeviceMapper devices;
    private final ProductCatalog catalog;
    private final IotGateway cloud;

    public List<AlertRule> list(String name, String product, String function, Integer status)
    {
        return rules.list(name, product, function, status);
    }

    public AlertRule read(Long id)
    {
        AlertRule rule = rules.find(id);
        if (rule == null)
        {
            throw new ServiceException(RULE_NOT_FOUND);
        }
        return rule;
    }

    private AlertRule mutable(Long id)
    {
        AlertRule rule = read(id);
        if (rule.isOfflineSample())
        {
            throw new ServiceException(SAMPLE_RULE_READ_ONLY);
        }
        return rule;
    }

    public List<Map<String, String>> options(String product)
    {
        catalog.require(product);
        return devices.list(null, product, null).stream().map(d -> Map.of(
            "iotId", d.getIotId(), "deviceName", d.getDeviceName())).collect(Collectors.toList());
    }

    public void save(Long id, AlertRule rule, String user)
    {
        if (id != null)
        {
            mutable(id);
        }
        AlertPolicy.validate(rule);
        rule.setId(id);
        rule.setAlertRuleName(rule.getAlertRuleName().trim());
        validateDevice(rule);
        rule.setProductName(catalog.require(rule.getProductKey()).getName());
        validateMetric(rule);
        try
        {
            if (id == null)
            {
                rule.setCreateBy(user);
                rules.insert(rule);
            }
            else
            {
                rule.setUpdateBy(user);
                if (rules.update(rule) == 0)
                {
                    throw new ServiceException(RULE_NOT_FOUND);
                }
            }
        }
        catch (DuplicateKeyException e)
        {
            throw new ServiceException("该报警规则名称已使用，请更换名称。");
        }
    }

    private void validateDevice(AlertRule rule)
    {
        if (AlertRule.ALL_DEVICES.equals(rule.getIotId()))
        {
            rule.setDeviceName("全部设备");
            return;
        }
        Device device = devices.find(rule.getIotId());
        if (device != null && device.isOfflineSample())
        {
            throw new ServiceException("离线样例仅供查看，请选择真实设备。");
        }
        if (device == null || !device.getProductKey().equals(rule.getProductKey()))
        {
            throw new ServiceException("该设备不属于所选产品或已移除，请重新选择。");
        }
        if (rule.getAlertDataType() == AlertRule.ELDER_ALERT
            && !AlertPolicy.supportsElderAlert(device.getPhysicalLocationType()))
        {
            throw new ServiceException("老人异常需关联随身设备或床位设备，请重新选择。");
        }
        rule.setDeviceName(device.getDeviceName());
    }

    private void validateMetric(AlertRule rule)
    {
        String module = rule.getModuleId();
        boolean anyService = !StringUtils.hasText(module) || ANY_MODULE.equals(module);
        boolean found = false;
        for (Map<String, Object> service : cloud.model(rule.getProductKey()))
        {
            if (!anyService && !module.equals(service.get("service_id")))
            {
                continue;
            }
            for (Object item : (List<?>) service.get(MODEL_PROPERTIES))
            {
                Map<?, ?> field = (Map<?, ?>) item;
                if (!rule.getFunctionId().equals(field.get("property_name")))
                {
                    continue;
                }
                if (found)
                {
                    throw new ServiceException("多个服务包含此指标，请指定所属服务。");
                }
                String type = String.valueOf(field.get("data_type")).toLowerCase(Locale.ROOT);
                if (!METRIC_TYPES.contains(type))
                {
                    throw new ServiceException("请使用数值或布尔型指标设置报警。");
                }
                if ("boolean".equals(type) && rule.getValue().compareTo(BigDecimal.ZERO) != 0
                        && rule.getValue().compareTo(BigDecimal.ONE) != 0)
                {
                    throw new ServiceException("布尔型指标的阈值只能为 0 或 1，请重新填写。");
                }
                rule.setModuleId((String) service.get("service_id"));
                rule.setModuleName((String) service.get("service_type"));
                String description = (String) field.get("description");
                rule.setFunctionName(StringUtils.hasText(description) ? description : rule.getFunctionId());
                found = true;
            }
        }
        if (!found)
        {
            throw new ServiceException(METRIC_NOT_FOUND);
        }
    }

    public void status(Long id, int status, String user)
    {
        if (status != 0 && status != 1)
        {
            throw new ServiceException(INVALID_RULE_STATUS);
        }
        AlertRule rule = mutable(id);
        if (status == 1)
        {
            validateDevice(rule);
        }
        if (rules.status(id, status, user) == 0)
        {
            throw new ServiceException(RULE_STATUS_CHANGED);
        }
    }

    public void remove(Long id)
    {
        mutable(id);
        if (rules.delete(id) == 0)
        {
            throw new ServiceException(RULE_ALREADY_DELETED);
        }
    }

    public Map<String, Object> recipients()
    {
        return Map.of("nurses", rules.staff("iot_nurse"), "repairers", rules.staff("iot_repair"),
            "assignments", rules.assignments());
    }

    @Transactional(rollbackFor = Exception.class)
    public void assign(Long elderId, List<Long> ids)
    {
        if (rules.lockResident(elderId) == null)
        {
            throw new ServiceException(RESIDENT_NOT_CHECKED_IN);
        }
        List<Long> nurses = ids.stream().distinct().collect(Collectors.toList());
        Set<Long> available = rules.staff("iot_nurse").stream().map(Receiver::getId).collect(Collectors.toSet());
        if (!available.containsAll(nurses))
        {
            throw new ServiceException(NURSE_UNAVAILABLE);
        }
        rules.clearNurses(elderId);
        if (!nurses.isEmpty())
        {
            rules.addNurses(elderId, nurses);
        }
    }
}
