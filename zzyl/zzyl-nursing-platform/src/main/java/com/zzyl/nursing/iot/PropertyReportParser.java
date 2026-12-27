package com.zzyl.nursing.iot;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 解析 IoTDA 属性上报，兼容下划线和驼峰两种字段名。
 *
 * @author zzyl
 */
@Component
@RequiredArgsConstructor
public class PropertyReportParser
{
    private static final String RESOURCE_FIELD = "resource";
    private static final String DEVICE_PROPERTY_RESOURCE = "device.property";
    private static final String EVENT_FIELD = "event";
    private static final String REPORT_EVENT = "report";
    private static final String BODY_FIELD = "body";
    private static final String SERVICES_FIELD = "services";
    private static final int MAX_SERVICE_ID_LENGTH = 128;
    private static final int MAX_PROPERTY_NAME_LENGTH = 128;
    private static final int MAX_PROPERTY_VALUE_LENGTH = 512;

    private final ObjectMapper json;

    public Optional<DeviceReport> parse(String message)
    {
        JsonNode root;
        try
        {
            root = json.readTree(message);
        }
        catch (JsonProcessingException e)
        {
            return Optional.empty();
        }
        if (!DEVICE_PROPERTY_RESOURCE.equals(root.path(RESOURCE_FIELD).asText())
                || !REPORT_EVENT.equals(root.path(EVENT_FIELD).asText()))
        {
            return Optional.empty();
        }

        JsonNode data = field(root, "notify_data", "notifyData");
        JsonNode header = data.path("header");
        String id = field(header, "device_id", "deviceId").asText("");
        String product = field(header, "product_id", "productId").asText("");
        if (id.isBlank() || product.isBlank())
        {
            return Optional.empty();
        }
        List<PropertyReading> values = new ArrayList<>();
        for (JsonNode service : data.path(BODY_FIELD).path(SERVICES_FIELD))
        {
            String serviceId = field(service, "service_id", "serviceId").asText("");
            if (serviceId.isBlank() || serviceId.length() > MAX_SERVICE_ID_LENGTH)
            {
                continue;
            }
            LocalDateTime time;
            try
            {
                time = IotTime.local(field(service, "event_time", "eventTime").asText(""));
            }
            catch (DateTimeParseException e)
            {
                // 一条转发可以包含多项服务，孤立的无效时间不影响其他服务。
                continue;
            }
            service.path("properties").fields().forEachRemaining(p -> {
                JsonNode value = p.getValue();
                if (!p.getKey().isBlank() && p.getKey().length() <= MAX_PROPERTY_NAME_LENGTH && value.isValueNode()
                        && !value.isNull() && value.asText().length() <= MAX_PROPERTY_VALUE_LENGTH)
                {
                    values.add(new PropertyReading(serviceId, p.getKey(), value.asText(), time));
                }
            });
        }
        return values.isEmpty() ? Optional.empty() : Optional.of(new DeviceReport(id, product, values));
    }

    private JsonNode field(JsonNode node, String snake, String camel)
    {
        return node.has(snake) ? node.path(snake) : node.path(camel);
    }
}
