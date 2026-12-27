package com.zzyl.nursing.iot;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zzyl.nursing.iot.mapper.DeviceDataMapper;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.RedisStringCommands.SetOption;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.types.Expiration;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.util.CollectionUtils;

/**
 * 按设备和绑定版本缓存各属性的最新读数，批量补查未命中的设备。
 *
 * @author zzyl
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class LatestReadings
{
    private static final TypeReference<List<DeviceData>> VALUES = new TypeReference<List<DeviceData>>() {};
    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final DeviceDataMapper mapper;

    private String key(Long deviceId, int version)
    {
        return "zzyl:iot:latest:" + deviceId + ":" + version;
    }

    @TransactionalEventListener
    public void afterCommit(ReportStored event)
    {
        Device device = event.getDevice();
        try
        {
            // 重读各属性最新一条，局部上报和迟到的消息都不能覆盖更晚的读数。
            List<DeviceData> values = mapper.latest(List.of(device.getId()));
            if (!values.isEmpty() && device.getBindingVersion().equals(values.get(0).getBindingVersion()))
            {
                store(Map.of(key(device.getId(), device.getBindingVersion()), values), SetOption.upsert());
            }
        }
        catch (RuntimeException e)
        {
            log.warn("S 设备快照暂时无法刷新，异常类型={}", e.getClass().getSimpleName());
        }
    }

    public void fill(List<SensorView> sensors)
    {
        if (sensors.isEmpty())
        {
            return;
        }
        List<String> keys = sensors.stream().map(d -> key(d.getId(), d.getBindingVersion())).collect(Collectors.toList());
        List<String> cached = load(keys);
        List<SensorView> missing = new ArrayList<>();
        for (int i = 0; i < sensors.size(); i++)
        {
            SensorView sensor = sensors.get(i);
            String value = cached == null ? null : cached.get(i);
            if (value != null)
            {
                try
                {
                    sensor.setDeviceDataVos(json.readValue(value, VALUES));
                    continue;
                }
                catch (JsonProcessingException e)
                {
                    log.warn("S 设备快照格式无效，已回查数据库");
                }
            }
            missing.add(sensor);
        }
        if (missing.isEmpty())
        {
            return;
        }
        List<Long> ids = missing.stream().map(SensorView::getId).collect(Collectors.toList());
        Map<String, List<DeviceData>> byDevice = mapper.latest(ids).stream()
            .collect(Collectors.groupingBy(d -> key(d.getDeviceId(), d.getBindingVersion())));
        Map<String, List<DeviceData>> snapshots = CollectionUtils.newHashMap(missing.size());
        for (SensorView sensor : missing)
        {
            String key = key(sensor.getId(), sensor.getBindingVersion());
            sensor.setDeviceDataVos(byDevice.getOrDefault(key, List.of()));
            snapshots.put(key, sensor.getDeviceDataVos());
        }
        // 回填期间可能有新上报，已有的快照不能被较早的查询结果覆盖。
        store(snapshots, SetOption.ifAbsent());
    }

    private List<String> load(List<String> keys)
    {
        try
        {
            return redis.opsForValue().multiGet(keys);
        }
        catch (RuntimeException e)
        {
            log.warn("S 批量读取设备快照失败，已回查数据库，异常类型={}", e.getClass().getSimpleName());
            return null;
        }
    }

    private void store(Map<String, List<DeviceData>> snapshots, SetOption option)
    {
        try
        {
            Map<String, byte[]> bytes = CollectionUtils.newHashMap(snapshots.size());
            for (Map.Entry<String, List<DeviceData>> entry : snapshots.entrySet())
            {
                bytes.put(entry.getKey(), json.writeValueAsBytes(entry.getValue()));
            }
            redis.executePipelined((RedisCallback<Object>) connection -> {
                bytes.forEach((key, value) -> connection.set(key.getBytes(StandardCharsets.UTF_8), value,
                    Expiration.seconds(120), option));
                return null;
            });
        }
        catch (JsonProcessingException | RuntimeException e)
        {
            log.warn("S 批量保存设备快照失败，异常类型={}", e.getClass().getSimpleName());
        }
    }
}
