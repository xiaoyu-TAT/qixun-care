package com.zzyl.nursing.iot;

import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.iot.mapper.AlertMapper;
import com.zzyl.nursing.iot.mapper.AlertRuleMapper;
import java.time.LocalDateTime;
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
    private final AlertRuleMapper rules;
    private final AlertMapper alerts;
    private final ApplicationEventPublisher events;

    @Transactional
    public boolean record(AlertRule rule, AlertRecord sample, LocalDateTime period)
    {
        // 锁定当前规则，避免调度过程中规则被停用、修改或重复执行。
        AlertRule current = rules.lock(rule.getId());
        if (current == null || current.getStatus() == 0 || !rule.getRevision().equals(current.getRevision())) return false;
        AlertRecord record = new AlertRecord();
        BeanUtils.copyProperties(sample, record);
        record.setAlertRuleId(rule.getId());
        record.setRevision(rule.getRevision());
        record.setAlertRuleName(rule.getAlertRuleName());
        record.setPeriodAt(period);
        record.setFunctionName(rule.getFunctionName());
        record.setType(rule.getAlertDataType());
        if (record.getType() == 1) record.setElderId(0L);
        record.setAlertReason(rule.getFunctionName() + " " + rule.getOperator() + " "
            + rule.getValue().stripTrailingZeros().toPlainString() + "，连续 " + rule.getDuration() + " 分钟");

        // 即使缓存失效，数据库也会阻止同一分钟重发以及沉默期内的重复报警。
        LocalDateTime last = alerts.lastPeriod(record);
        if (last != null && (!period.isAfter(last) || period.isBefore(last.plusMinutes(rule.getAlertSilentPeriod()))))
            return false;
        alerts.insert(record);
        alerts.addRecipients(record);
        events.publishEvent(new AlertChange(record, alerts.recipients(record.getId()), false));
        return true;
    }

    public List<AlertRecord> inbox(AlertQuery query, Long user)
    {
        return alerts.list(query, user);
    }

    @Transactional
    public void resolve(Long id, Long user, String name, String result)
    {
        AlertRecord record = alerts.find(id, user);
        if (record == null) throw new ServiceException("你没有处理这条报警的权限，请返回自己的报警列表。", 403);
        if (record.getStatus() == 1 || alerts.resolve(id, user, name, result.trim()) == 0)
            throw new ServiceException("报警已被处理，请刷新列表查看结果。");
        events.publishEvent(new AlertChange(record, alerts.recipients(id), true));
    }
}
