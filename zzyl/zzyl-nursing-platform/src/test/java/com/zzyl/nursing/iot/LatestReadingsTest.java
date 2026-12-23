package com.zzyl.nursing.iot;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zzyl.nursing.iot.mapper.DeviceDataMapper;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LatestReadingsTest
{
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final DeviceDataMapper mapper = mock(DeviceDataMapper.class);
    private final LatestReadings readings = new LatestReadings(redis, new ObjectMapper(), mapper);

    @Test
    @SuppressWarnings("unchecked")
    void batchesMissesAndNeverReusesAnEarlierBinding()
    {
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        List<String> keys = List.of("zzyl:iot:latest:3:1", "zzyl:iot:latest:4:2", "zzyl:iot:latest:5:1");
        when(values.multiGet(keys)).thenReturn(Arrays.asList("[{\"dataValue\":\"29\"}]", null, null));
        DeviceData old = new DeviceData();
        old.setDeviceId(4L);
        old.setBindingVersion(1);
        DeviceData current = new DeviceData();
        current.setDeviceId(5L);
        current.setBindingVersion(1);
        when(mapper.latest(List.of(4L, 5L))).thenReturn(List.of(old, current));

        List<SensorView> devices = List.of(sensor(3L, 1), sensor(4L, 2), sensor(5L, 1));
        readings.fill(devices);
        assertEquals("29", devices.get(0).getDeviceDataVos().get(0).getDataValue());
        assertTrue(devices.get(1).getDeviceDataVos().isEmpty());
        assertEquals(List.of(current), devices.get(2).getDeviceDataVos());
        verify(mapper).latest(List.of(4L, 5L));
        verifyNoMoreInteractions(mapper);
    }

    private SensorView sensor(Long id, int version)
    {
        SensorView result = new SensorView();
        result.setId(id);
        result.setBindingVersion(version);
        return result;
    }
}
