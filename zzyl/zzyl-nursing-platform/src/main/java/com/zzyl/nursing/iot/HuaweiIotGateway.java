package com.zzyl.nursing.iot;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.huaweicloud.sdk.core.auth.BasicCredentials;
import com.huaweicloud.sdk.core.exception.ServiceResponseException;
import com.huaweicloud.sdk.core.http.HttpConfig;
import com.huaweicloud.sdk.core.region.Region;
import com.huaweicloud.sdk.iotda.v5.IoTDAClient;
import com.huaweicloud.sdk.iotda.v5.model.*;
import com.zzyl.common.constant.HttpStatus;
import com.zzyl.common.exception.ServiceException;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 调用华为云 IoTDA 查询产品、管理设备和下发指令，将云端错误转为业务提示。
 *
 * @author zzyl
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class HuaweiIotGateway implements IotGateway
{
    private final IotSettings settings;
    private final ObjectMapper json;
    private IoTDAClient client;

    private synchronized IoTDAClient client()
    {
        if (client != null)
        {
            return client;
        }
        if (settings.getAk().isBlank() || settings.getSk().isBlank() || settings.getEndpoint().isBlank()
                || settings.getProjectId().isBlank() || settings.getAppId().isBlank())
        {
            throw new ServiceException("尚未配置 IoTDA，请联系管理员配置应用接入信息。");
        }
        BasicCredentials auth = new BasicCredentials().withAk(settings.getAk()).withSk(settings.getSk())
            .withDerivedPredicate(BasicCredentials.DEFAULT_DERIVED_PREDICATE).withProjectId(settings.getProjectId());
        client = IoTDAClient.newBuilder().withCredential(auth)
            .withRegion(new Region(settings.getRegion(), settings.getEndpoint()))
            .withHttpConfig(HttpConfig.getDefaultHttpConfig().withTimeout(8)).build();
        return client;
    }

    private <T> T request(String operation, Function<IoTDAClient, T> call)
    {
        try
        {
            return call.apply(client());
        }
        catch (ServiceException e)
        {
            throw e;
        }
        catch (ServiceResponseException e)
        {
            int status = e.getHttpStatusCode();
            log.warn("IoTDA 操作未成功，操作={} 状态={} 错误码={}", operation, status, e.getErrorCode());
            if (status == HttpStatus.UNAUTHORIZED || status == HttpStatus.FORBIDDEN)
            {
                throw new ServiceException("IoTDA 认证或授权失败，请联系管理员核对接入配置和权限。");
            }
            if (status == HttpStatus.CONFLICT)
            {
                throw new ServiceException("设备已在云端注册，请核对标识码并选择绑定已有设备。");
            }
            if (status == HttpStatus.NOT_FOUND)
            {
                throw new ServiceException("云端未找到对应资源，请核对设备 ID 或重新同步产品。");
            }
            if (status == HttpStatus.BAD_REQUEST)
            {
                throw new ServiceException("云端未接受此次操作，请核对产品和设备信息后重试。");
            }
            throw unavailable();
        }
        catch (RuntimeException e)
        {
            log.error("S IoTDA 操作失败，操作={} 类型={}", operation, e.getClass().getSimpleName());
            throw unavailable();
        }
    }

    private ServiceException unavailable()
    {
        return new ServiceException("物联网服务暂时不可用，请稍后重试。若问题持续，请联系管理员。");
    }

    @Override
    public List<Product> products()
    {
        return request("同步产品", api -> {
            List<Product> result = new ArrayList<>();
            int pageSize = 50;
            String marker = null;
            while (true)
            {
                ListProductsResponse page = api.listProducts(new ListProductsRequest().withAppId(settings.getAppId())
                    .withLimit(pageSize).withMarker(marker));
                for (ProductSummary p : page.getProducts())
                {
                    result.add(new Product(p.getProductId(), p.getName()));
                }
                if (page.getProducts().size() < pageSize)
                {
                    return result;
                }
                String next = page.getPage().getMarker();
                if (next == null || next.isBlank() || next.equals(marker))
                {
                    throw unavailable();
                }
                marker = next;
            }
        });
    }

    @Override
    public List<Map<String, Object>> model(String productKey)
    {
        return request("查询产品模型", api -> {
            List<Map<String, Object>> model = new ArrayList<>();
            List<ServiceCapability> services = api.showProduct(new ShowProductRequest().withProductId(productKey))
                .getServiceCapabilities();
            if (services == null)
            {
                return model;
            }
            for (ServiceCapability service : services)
            {
                List<Map<String, Object>> fields = new ArrayList<>();
                if (service.getProperties() == null)
                {
                    continue;
                }
                for (ServiceProperty property : service.getProperties())
                {
                    Map<String, Object> field = new LinkedHashMap<>();
                    field.put("property_name", property.getPropertyName());
                    field.put("description", property.getDescription());
                    field.put("data_type", property.getDataType());
                    field.put("unit", property.getUnit());
                    field.put("min", property.getMin());
                    field.put("max", property.getMax());
                    field.put("step", property.getStep());
                    field.put("method", property.getMethod());
                    field.put("required", property.getRequired());
                    field.put("max_length", property.getMaxLength());
                    fields.add(field);
                }
                model.add(Map.of("service_id", service.getServiceId(), "service_type", service.getServiceType(),
                        "properties", fields));
            }
            return model;
        });
    }

    @Override
    public Registration register(Device device)
    {
        return request("注册设备", api -> {
            AddDevice body = new AddDevice().withAppId(settings.getAppId()).withProductId(device.getProductKey())
                .withDeviceId(device.getIotId()).withNodeId(device.getNodeId()).withDeviceName(device.getDeviceName())
                .withAuthInfo(new AuthInfo().withAuthType("SECRET"));
            AddDeviceResponse result = api.addDevice(new AddDeviceRequest().withBody(body));
            return new Registration(result.getDeviceId(), result.getAuthInfo().getSecret());
        });
    }

    @Override
    public CloudDevice describe(String iotId)
    {
        return request("查询设备", api -> {
            ShowDeviceResponse d = api.showDevice(new ShowDeviceRequest().withDeviceId(iotId));
            return new CloudDevice(d.getProductId(), d.getNodeId(), d.getStatus(), d.getActiveTime());
        });
    }

    @Override
    public void rename(String iotId, String name)
    {
        request("修改设备", api -> api.updateDevice(new UpdateDeviceRequest().withDeviceId(iotId)
            .withBody(new UpdateDevice().withDeviceName(name))));
    }

    @Override
    public void delete(String iotId)
    {
        request("删除设备", api -> api.deleteDevice(new DeleteDeviceRequest().withDeviceId(iotId)));
    }

    @Override
    public List<PropertyReading> shadow(String iotId)
    {
        return request("查询设备影子", api -> {
            List<DeviceShadowData> services = api.showDeviceShadow(new ShowDeviceShadowRequest()
                .withDeviceId(iotId)).getShadow();
            List<PropertyReading> values = new ArrayList<>();
            if (services == null)
            {
                return values;
            }
            for (DeviceShadowData service : services)
            {
                DeviceShadowProperties report = service.getReported();
                if (report == null || report.getProperties() == null || report.getEventTime() == null)
                {
                    continue;
                }
                LocalDateTime at = IotTime.local(report.getEventTime());
                JsonNode data = json.valueToTree(report.getProperties());
                data.fields().forEachRemaining(p -> values.add(new PropertyReading(service.getServiceId(),
                    p.getKey(), p.getValue().asText(), at)));
            }
            return values;
        });
    }

    @Override
    public boolean open(String iotId)
    {
        if (settings.getDoorService().isBlank() || settings.getDoorCommand().isBlank())
        {
            throw new ServiceException("尚未配置门禁指令，请联系管理员配置后再试。");
        }
        return request("门禁开门", api -> {
            DeviceCommandRequest body = new DeviceCommandRequest().withServiceId(settings.getDoorService())
                .withCommandName(settings.getDoorCommand()).withParas(Collections.emptyMap());
            CreateCommandResponse result = api.createCommand(new CreateCommandRequest().withDeviceId(iotId).withBody(body));
            JsonNode reply = json.valueToTree(result.getResponse());
            return "1".equals(reply.path(settings.getDoorResult()).asText());
        });
    }
}
