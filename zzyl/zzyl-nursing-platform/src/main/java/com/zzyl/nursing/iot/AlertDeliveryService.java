package com.zzyl.nursing.iot;

import com.zzyl.nursing.iot.mapper.AlertDeliveryMapper;
import com.zzyl.common.exception.ServiceException;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 维护报警提醒的投递状态，在重试前核实提醒是否仍然有效。
 *
 * @author zzyl
 */
@Service
@RequiredArgsConstructor
public class AlertDeliveryService
{
    private final AlertDeliveryMapper mapper;
    private static final int[] WAIT_MINUTES = {2, 4, 8, 16};

    @Transactional(rollbackFor = Exception.class)
    public AlertNotice reserve(AlertNotice candidate, LocalDateTime now)
    {
        int attempt = candidate.getAttempts();
        LocalDateTime next = attempt < WAIT_MINUTES.length ? now.plusMinutes(WAIT_MINUTES[attempt]) : null;
        // 先原子占用本轮重试机会，事务提交后才接触网络。最后一次也要留出回执时间。
        if (mapper.reserve(candidate, now, next) == 0 || next == null)
        {
            return null;
        }
        AlertNotice active = mapper.current(candidate.getId());
        if (active == null)
        {
            mapper.invalidate(candidate.getId());
        }
        return active;
    }

    public List<AlertNotice> pending(Long user)
    {
        return mapper.pending(user);
    }

    public void acknowledge(Long user, List<Long> ids)
    {
        mapper.acknowledge(user, ids);
    }

    public List<AlertNotice> failed(Long user)
    {
        return mapper.failed(user);
    }

    public void retry(Long user, Long id)
    {
        if (mapper.requeue(user, id) != 1)
        {
            throw new ServiceException("该提醒已更新或不在你的收件范围，请刷新后查看。");
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void capture(AlertChange change)
    {
        Long id = change.getRecord().getId();
        // 只保存提醒的接收关系。接单和办结刷新列表，不再弹出旧提醒。
        if (change.getNotifyType() == AlertChange.CREATED)
        {
            mapper.enqueue(id, AlertChange.CREATED);
        }
        else if (change.getNotifyType() == AlertChange.CLAIMED || change.getNotifyType() == AlertChange.RESOLVED)
        {
            mapper.cancel(id);
        }
    }
}
