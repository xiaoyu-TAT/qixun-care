package com.zzyl.nursing.iot;

import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.iot.mapper.AlertDutyMapper;
import com.zzyl.nursing.iot.mapper.AlertMapper;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Service
public class AlertDutyService
{
    private enum Transfer { OFFER, WITHDRAW, ACCEPT, REASSIGN }

    private final AlertDutyMapper duties;
    private final AlertMapper alerts;
    private final ApplicationEventPublisher events;
    private final int minutes;

    public AlertDutyService(AlertDutyMapper duties, AlertMapper alerts, ApplicationEventPublisher events,
                            @Value("${ZZYL_ALERT_HANDLE_MINUTES:30}") int minutes)
    {
        this.duties = duties;
        this.alerts = alerts;
        this.events = events;
        this.minutes = minutes;
    }

    @Transactional(readOnly = true)
    public AlertDuty detail(Long id, Long user, boolean canHandle, boolean supervisor)
    {
        AlertDuty duty = received(id, user, false);
        duty.setTimeline(duties.timeline(id));
        if (duty.getStatus() == 2)
        {
            var eligible = duties.eligible(id, false);
            duty.setOwnerValid(includes(eligible, duty.getOwnerId()));
            if ((canHandle && duty.isOwnedByMe() && duty.isOwnerValid() && duty.getHandoverTo() == null)
                || (supervisor && !duty.isOwnerValid()))
            {
                duty.setCandidates(eligible.stream().filter(c -> !c.getId().equals(duty.getOwnerId()))
                    .collect(Collectors.toList()));
            }
        }
        return duty;
    }

    private AlertDuty received(Long id, Long user, boolean lock)
    {
        AlertDuty duty = duties.read(id, user, lock);
        if (duty == null) throw new ServiceException("你没有查看这条报警的权限，请返回自己的报警列表。", 403);
        return duty;
    }

    private AlertDuty lock(Long id, Long user, Long version)
    {
        AlertDuty duty = received(id, user, true);
        if (duty.getStatus() != 2 || !duty.getVersion().equals(version)) throw changed();
        return duty;
    }

    private static boolean includes(List<AlertDuty.Candidate> eligible, Long user)
    {
        return eligible.stream().anyMatch(c -> c.getId().equals(user));
    }

    private static ServiceException changed()
    {
        return new ServiceException("报警状态已变化，请刷新列表查看。");
    }

    private static void requireOwner(AlertDuty duty)
    {
        if (!duty.isOwnedByMe()) throw new ServiceException("只有当前负责人可以交班或撤回，请刷新列表查看。", 403);
    }

    @Transactional
    public void offer(Long id, Long user, Long version, Long target, String reason)
    {
        AlertDuty duty = lock(id, user, version);
        requireOwner(duty);
        if (duty.getHandoverTo() != null) throw new ServiceException("已在等待接班确认，请先撤回原交班。");
        var eligible = duties.eligible(id, true);
        if (!includes(eligible, user)) throw new ServiceException("你的处理权限已失效，请联系主管转派。", 403);
        requireTarget(duty, eligible, target);
        change(duty, user, Transfer.OFFER, target, reason.trim());
    }

    @Transactional
    public void withdraw(Long id, Long user, Long version)
    {
        AlertDuty duty = lock(id, user, version);
        requireOwner(duty);
        if (duty.getHandoverTo() == null) throw changed();
        if (!includes(duties.eligible(id, true), user))
            throw new ServiceException("你的处理权限已失效，请联系主管转派。", 403);
        change(duty, user, Transfer.WITHDRAW, duty.getHandoverTo(), null);
    }

    @Transactional
    public void accept(Long id, Long user, Long version)
    {
        AlertDuty duty = lock(id, user, version);
        if (!duty.isAwaitingMe() || !includes(duties.eligible(id, true), user))
            throw new ServiceException("你不能确认这次交班，请联系当前负责人核对接班人。", 403);
        change(duty, user, Transfer.ACCEPT, user, null);
    }

    @Transactional
    public void reassign(Long id, Long user, Long version, Long target, String reason)
    {
        AlertDuty duty = lock(id, user, version);
        var eligible = duties.eligible(id, true);
        if (includes(eligible, duty.getOwnerId()))
            throw new ServiceException("当前负责人仍可处理，请由负责人发起交班。");
        requireTarget(duty, eligible, target);
        change(duty, user, Transfer.REASSIGN, target, reason.trim());
    }

    private static void requireTarget(AlertDuty duty, List<AlertDuty.Candidate> eligible, Long target)
    {
        if (target.equals(duty.getOwnerId()) || !includes(eligible, target))
            throw new ServiceException("接班人不可用，请重新选择有处理权限的其他原收件人。");
    }

    private void change(AlertDuty duty, Long user, Transfer action, Long target, String reason)
    {
        Long id = duty.getId();
        boolean transferred = action == Transfer.ACCEPT || action == Transfer.REASSIGN;
        Long owner = transferred ? target : duty.getOwnerId();
        Long pending = action == Transfer.OFFER ? target : null;
        if (duties.change(duty, owner, pending) != 1) throw changed();
        duties.append(id, action.name(), user, duty.getOwnerId(), target, reason);
        duties.cancelTransfer(id, transferred ? duty.getOwnerId() : null);
        List<Long> recipients = alerts.recipients(id);
        if (action == Transfer.OFFER || action == Transfer.REASSIGN)
        {
            int kind = action == Transfer.OFFER ? AlertChange.OFFER : AlertChange.REASSIGN;
            duties.enqueue(id, target, kind, duty.getVersion() + 1);
            publish(duty, List.of(target), kind);
            recipients = recipients.stream().filter(u -> !u.equals(target)).collect(Collectors.toList());
        }
        publish(duty, recipients, AlertChange.DUTY_CHANGED);
    }

    private void publish(AlertDuty duty, List<Long> recipients, int kind)
    {
        AlertRecord record = new AlertRecord();
        record.setId(duty.getId());
        record.setType(duty.getType());
        events.publishEvent(new AlertChange(record, recipients, kind));
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void start(AlertChange change)
    {
        if (minutes > 0 && change.getNotifyType() == AlertChange.CLAIMED)
            duties.start(change.getRecord().getId(), minutes);
    }

    public List<Long> due(LocalDateTime now)
    {
        return duties.due(now);
    }

    @Transactional
    public void follow(Long id, LocalDateTime now)
    {
        // 与接班和办结共用报警行锁，提醒不改变归属，也不重算接单时限。
        AlertDuty duty = duties.lockDue(id, now);
        if (duty == null) return;
        var recipients = duties.eligible(id, true).stream().map(AlertDuty.Candidate::getId)
            .filter(u -> u == 1L || u.equals(duty.getOwnerId())).collect(Collectors.toList());
        if (recipients.isEmpty() || duties.markFollowed(id, now) != 1) return;
        for (Long user : recipients) duties.enqueue(id, user, AlertChange.FOLLOW, duty.getVersion());
        duties.append(id, "FOLLOW", null, duty.getOwnerId(), null, null);
        publish(duty, recipients, AlertChange.FOLLOW);
    }
}
