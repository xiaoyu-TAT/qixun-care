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

@Component
@RequiredArgsConstructor
public class PropertyReportParser
{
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
        if (!"device.property".equals(root.path("resource").asText()) || !"report".equals(root.path("event").asText()))
            return Optional.empty();

        JsonNode data = field(root, "notify_data", "notifyData");
        JsonNode header = data.path("header");
        String id = field(header, "device_id", "deviceId").asText("");
        String product = field(header, "product_id", "productId").asText("");
        if (id.isBlank() || product.isBlank()) return Optional.empty();
        List<PropertyReading> values = new ArrayList<>();
        for (JsonNode service : data.path("body").path("services"))
        {
            String serviceId = field(service, "service_id", "serviceId").asText("");
            if (serviceId.isBlank() || serviceId.length() > 128) continue;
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
                if (!p.getKey().isBlank() && p.getKey().length() <= 128 && value.isValueNode()
                        && !value.isNull() && value.asText().length() <= 512)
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
