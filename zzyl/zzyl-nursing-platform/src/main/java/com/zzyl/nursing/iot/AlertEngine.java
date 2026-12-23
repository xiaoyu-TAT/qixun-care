package com.zzyl.nursing.iot;

import com.zzyl.nursing.iot.mapper.AlertMapper;
import com.zzyl.nursing.iot.mapper.AlertRuleMapper;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@RequiredArgsConstructor
public class AlertEngine
{
    private final AlertRuleMapper rules;
    private final AlertMapper alerts;
    private final StringRedisTemplate redis;
    private final AlertService service;

    public void evaluate(LocalDateTime period)
    {
        List<AlertRule> enabled = rules.list(null, null, null, 1);
        if (enabled.isEmpty()) return;
        Map<String, List<AlertRule>> byProduct = enabled.stream().collect(Collectors.groupingBy(AlertRule::getProductKey));
        for (AlertRecord sample : alerts.samples(period, period.plusMinutes(1)))
        {
            for (AlertRule rule : byProduct.getOrDefault(sample.getProductKey(), List.of()))
            {
                if (!applicable(rule, sample)) continue;
                try
                {
                    check(rule, sample, period);
                }
                catch (RuntimeException e)
                {
                    log.error("S 报警判断失败，规则={} 异常类型={}", rule.getId(), e.getClass().getSimpleName());
                }
            }
        }
    }

    private boolean applicable(AlertRule rule, AlertRecord sample)
    {
        return rule.getModuleId().equals(sample.getServiceId())
            && rule.getFunctionId().equals(sample.getFunctionId())
            && ("-1".equals(rule.getIotId()) || rule.getIotId().equals(sample.getIotId()))
            && !rule.getUpdateTime().isAfter(sample.getAlarmTime())
            && (rule.getAlertDataType() == 1 || sample.getElderId() != null);
    }

    private void check(AlertRule rule, AlertRecord sample, LocalDateTime period)
    {
        String key = rule.getId() + ":" + rule.getRevision() + ":" + sample.getDeviceId() + ":"
            + sample.getBindingVersion() + ":" + (rule.getAlertDataType() == 0 ? sample.getElderId() : 0L);
        String counter = "iot:alert_trigger_count:" + key;
        String silent = "iot:alert_silent:" + key;
        if (!AlertPolicy.inPeriod(rule, sample.getAlarmTime()) || !AlertPolicy.matches(rule, sample.getDataValue()))
        {
            redis.delete(counter);
            return;
        }

        long minute = period.atZone(IotTime.ZONE).toEpochSecond() / 60;
        int count = AlertPolicy.count(redis.opsForValue().get(counter), minute);
        redis.opsForValue().set(counter, minute + ":" + count, Duration.ofMinutes(3));
        if (count < rule.getDuration()) return;
        String until = redis.opsForValue().get(silent);
        if (until != null && minute < Long.parseLong(until)) return;
        if (service.record(rule, sample, period))
        {
            // 保留本分钟已处理的标记，手动重跑不能把这一分钟当作下一个连续周期的起点。
            redis.opsForValue().set(counter, minute + ":0", Duration.ofMinutes(3));
            if (rule.getAlertSilentPeriod() > 0)
                redis.opsForValue().set(silent, Long.toString(minute + rule.getAlertSilentPeriod()),
                    Duration.ofMinutes(rule.getAlertSilentPeriod()));
        }
    }
}
