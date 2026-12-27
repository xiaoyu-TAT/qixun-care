package com.zzyl.nursing.iot;

import com.zzyl.common.utils.JobMetrics;
import com.zzyl.nursing.iot.mapper.AlertMapper;
import com.zzyl.nursing.iot.mapper.AlertRuleMapper;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 筛选适用的报警规则和上报超时设备，逐项交给报警服务复核。
 *
 * @author zzyl
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class AlertEngine
{
    /** 每分钟首判上一个完整分钟，同时重查此前四分钟，允许上报迟到。 */
    private static final int WINDOW_MINUTES = 5;
    private final AlertRuleMapper rules;
    private final AlertMapper alerts;
    private final AlertService service;

    public void evaluate(LocalDateTime period)
    {
        Map<String, List<AlertRule>> byProduct = rules.list(null, null, null, 1).stream()
            .filter(rule -> !rule.isOfflineSample())
            .collect(Collectors.groupingBy(AlertRule::getProductKey));
        if (byProduct.isEmpty())
        {
            return;
        }
        LocalDateTime end = period.truncatedTo(ChronoUnit.MINUTES).plusMinutes(1);
        LocalDateTime start = end.minusMinutes(WINDOW_MINUTES);
        // 锁前只定位有上报的指标。正常值也可能在最后一次补判取锁前变成异常。
        for (AlertRecord source : alerts.sources(start, end))
        {
            for (AlertRule rule : byProduct.getOrDefault(source.getProductKey(), List.of()))
            {
                if (!applicable(rule, source))
                {
                    continue;
                }
                try
                {
                    service.evaluate(rule, source, start, end);
                }
                catch (RuntimeException e)
                {
                    JobMetrics.itemFailed();
                    log.error("S 报警判断失败，规则={} 异常类型={}", rule.getId(), e.getClass().getSimpleName());
                }
            }
        }
    }

    /** 无上报时也要检查，独立于指标阈值规则及其补判窗口。 */
    public void checkReports(Clock clock, int minutes)
    {
        if (minutes <= 0)
        {
            return;
        }
        for (AlertRecord device : alerts.reportTimeouts(null, LocalDateTime.now(clock), minutes))
        {
            try
            {
                service.checkReport(device, clock, minutes);
            }
            catch (RuntimeException e)
            {
                JobMetrics.itemFailed();
                log.error("S 设备上报检查失败，设备={} 异常类型={}", device.getDeviceId(), e.getClass().getSimpleName());
            }
        }
    }

    private boolean applicable(AlertRule rule, AlertRecord source)
    {
        return rule.getModuleId().equals(source.getServiceId())
            && rule.getFunctionId().equals(source.getFunctionId())
            && (AlertRule.ALL_DEVICES.equals(rule.getIotId()) || rule.getIotId().equals(source.getIotId()))
            && (rule.getAlertDataType() == AlertRule.DEVICE_ALERT
                || AlertPolicy.supportsElderAlert(source.getPhysicalLocationType()));
    }
}
