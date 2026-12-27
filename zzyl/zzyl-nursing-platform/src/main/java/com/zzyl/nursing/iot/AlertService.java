package com.zzyl.nursing.iot;

import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.iot.mapper.AlertMapper;
import com.zzyl.nursing.iot.mapper.AlertRuleMapper;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AlertService
{
    private static final int HISTORY_BATCH_MINUTES = 60;
    private static final DateTimeFormatter CHECK_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final AlertRuleMapper rules;
    private final AlertMapper alerts;
    private final ApplicationEventPublisher events;

    @Transactional
    public void evaluate(AlertRule candidate, AlertRecord source, LocalDateTime start, LocalDateTime end)
    {
        AlertRule rule = rules.lock(candidate.getId());
        if (rule == null || rule.getStatus() == 0 || !candidate.getRevision().equals(rule.getRevision())) return;
        // 与上报入库共用设备行锁。取锁后才读值，判定和写入使用同一条分钟末快照。
        AlertMapper.Scope scope = alerts.lockSource(source, rule.getAlertDataType());
        if (scope == null || (rule.getAlertDataType() == 0 && scope.getElderId() == null)) return;
        LocalDateTime since = later(scope.getSince(), rule.getUpdateTime());
        if (!since.isBefore(end)) return;
        for (AlertRecord sample : alerts.minutes(source, later(start, since), end))
        {
            if (scope.getUntil() != null && sample.getAlarmTime().isAfter(scope.getUntil())) continue;
            if (AlertPolicy.hit(rule, sample)) record(rule, sample, scope.getElderId(), since);
        }
    }

    private void record(AlertRule rule, AlertRecord sample, Long elderId, LocalDateTime since)
    {
        LocalDateTime period = sample.getAlarmTime().truncatedTo(ChronoUnit.MINUTES);
        if (period.minusMinutes(rule.getDuration() - 1L).isBefore(since.truncatedTo(ChronoUnit.MINUTES))) return;
        AlertRecord record = new AlertRecord();
        BeanUtils.copyProperties(sample, record);
        record.setAlertRuleId(rule.getId());
        record.setRevision(rule.getRevision());
        record.setAlertRuleName(rule.getAlertRuleName());
        record.setPeriodAt(period);
        record.setFunctionName(rule.getFunctionName());
        record.setType(rule.getAlertDataType());
        record.setElderId(record.getType() == 0 ? elderId : 0L);

        // 已发事件两侧都要留足沉默期和完整的持续周期。老人异常只看本次入住。
        int gap = Math.max(rule.getDuration(), rule.getAlertSilentPeriod());
        LocalDateTime boundary = record.getType() == 0 ? since : rule.getUpdateTime();
        LocalDateTime from = later(period.minusMinutes(gap - 1L), boundary.truncatedTo(ChronoUnit.MINUTES));
        if (alerts.overlaps(record, from, period.plusMinutes(gap), boundary)) return;
        if (!precedingMinutesHit(rule, record, since)) return;
        record.setAlertReason(rule.getFunctionName() + " " + rule.getOperator() + " "
            + rule.getValue().stripTrailingZeros().toPlainString() + "，连续 " + rule.getDuration() + " 分钟");
        notifyRecipients(record);
    }

    @Transactional
    public void checkReport(AlertRecord candidate, Clock clock, int minutes)
    {
        // 床位和手表都要锁定本次入住。等待锁期间可能已补齐数据、改绑或退住。
        AlertMapper.Scope scope = alerts.lockSource(candidate, 0);
        if (scope == null) return;
        LocalDateTime now = LocalDateTime.now(clock).truncatedTo(ChronoUnit.MILLIS);
        List<AlertRecord> due = alerts.reportTimeouts(candidate.getDeviceId(), now, minutes);
        if (due.isEmpty()) return;
        AlertRecord record = due.get(0);
        // 0 保留给内置检查，普通报警规则的自增主键从 1 开始。
        record.setAlertRuleId(0L);
        record.setRevision(1);
        record.setAlertRuleName("长时间未上报");
        record.setFunctionId("ReportTimeout");
        record.setFunctionName("设备上报状态");
        record.setPeriodAt(now.truncatedTo(ChronoUnit.MINUTES));
        record.setAlarmTime(now);
        record.setDataValue("无有效上报");
        record.setType(1);
        record.setElderId(0L);
        record.setAlertReason("截至 " + now.format(CHECK_TIME)
            + "，已连续至少 " + minutes + " 分钟未收到有效读数，请检查设备和上报链路。");
        notifyRecipients(record);
    }

    private void notifyRecipients(AlertRecord record)
    {
        alerts.insert(record);
        alerts.addRecipients(record);
        events.publishEvent(new AlertChange(record, alerts.recipients(record.getId()), AlertChange.CREATED));
    }

    // 持续周期没有业务上限。向前分批验证，遇到空缺或正常值立即停止。
    private boolean precedingMinutesHit(AlertRule rule, AlertRecord record, LocalDateTime since)
    {
        LocalDateTime end = record.getPeriodAt();
        int remaining = rule.getDuration() - 1;
        while (remaining > 0)
        {
            int count = Math.min(remaining, HISTORY_BATCH_MINUTES);
            LocalDateTime first = end.minusMinutes(count);
            List<AlertRecord> minutes = alerts.minutes(record, later(first, since), end);
            if (!AlertPolicy.continuous(rule, minutes, first, count)) return false;
            remaining -= count;
            end = first;
        }
        return true;
    }

    private static LocalDateTime later(LocalDateTime a, LocalDateTime b)
    {
        return a.isAfter(b) ? a : b;
    }

    public List<AlertRecord> inbox(AlertQuery query, Long user)
    {
        return alerts.list(query, user);
    }

    private AlertRecord received(Long id, Long user)
    {
        AlertRecord record = alerts.find(id, user);
        if (record == null) throw new ServiceException("你没有处理这条报警的权限，请返回自己的报警列表。", 403);
        if (record.getStatus() == 1) throw new ServiceException("报警已完成，请刷新列表查看结果。");
        if (!alerts.canHandle(user))
            throw new ServiceException("你的处理权限已失效，请联系主管核对账号或转派报警。", 403);
        return record;
    }

    @Transactional
    public void claim(Long id, Long user)
    {
        AlertRecord record = received(id, user);
        // 接单归属由条件更新决定，不能依赖先前读到的状态。
        if (alerts.claim(id, user) != 1)
            throw new ServiceException("该报警已接单或已完成，请刷新列表查看。");
        events.publishEvent(new AlertChange(record, alerts.recipients(id), AlertChange.CLAIMED));
    }

    @Transactional
    public void resolve(Long id, Long user, String name, String result)
    {
        AlertRecord record = received(id, user);
        if (record.getStatus() == 0) throw new ServiceException("请先确认接单，再填写处理结果。");
        if (!Boolean.TRUE.equals(record.getOwnedByMe()))
            throw new ServiceException("该报警已由其他员工接单，请返回列表查看进度。", 403);
        if (alerts.resolve(id, user, name, result.trim()) != 1)
            throw new ServiceException("报警状态已变化，请刷新列表查看。");
        events.publishEvent(new AlertChange(record, alerts.recipients(id), AlertChange.RESOLVED));
    }
}
