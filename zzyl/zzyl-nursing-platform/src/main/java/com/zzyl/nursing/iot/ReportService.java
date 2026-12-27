package com.zzyl.nursing.iot;

import com.zzyl.nursing.iot.mapper.DeviceDataMapper;
import com.zzyl.nursing.iot.mapper.DeviceMapper;
import com.zzyl.common.exception.ServiceException;
import java.util.Collections;
import java.util.List;
import org.springframework.util.StringUtils;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 按当前设备绑定筛选并批量保存上报读数，提供历史列表和时序查询。
 *
 * @author zzyl
 */
@Service
@RequiredArgsConstructor
public class ReportService
{
    private final DeviceMapper devices;
    private final DeviceDataMapper data;
    private final ApplicationEventPublisher events;

    public List<DeviceData> list(DataQuery query)
    {
        return data.list(query);
    }

    public List<PropertyReading> series(DataQuery query)
    {
        if (!StringUtils.hasText(query.getIotId()) || !StringUtils.hasText(query.getServiceId())
                || !StringUtils.hasText(query.getFunctionId()))
        {
            throw new ServiceException("请先选择要查看的设备和指标。");
        }
        List<PropertyReading> values = data.series(query);
        Collections.reverse(values);
        return values;
    }

    @Transactional(rollbackFor = Exception.class)
    public void accept(DeviceReport report)
    {
        Device device = devices.lockByIotId(report.getIotId());
        if (device == null || device.isOfflineSample() || !device.getProductKey().equals(report.getProductKey()))
        {
            return;
        }
        List<PropertyReading> current = report.getValues().stream()
            .filter(value -> !value.getEventTime().isBefore(device.getBindingTime()))
            .collect(Collectors.toList());
        if (current.isEmpty())
        {
            return;
        }
        data.insertBatch(device, current);
        events.publishEvent(new ReportStored(device));
    }
}
