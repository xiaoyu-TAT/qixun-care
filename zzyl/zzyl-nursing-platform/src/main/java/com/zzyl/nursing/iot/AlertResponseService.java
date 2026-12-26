package com.zzyl.nursing.iot;

import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.iot.mapper.AlertResponseMapper;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Service
public class AlertResponseService
{
    private final AlertResponseMapper mapper;
    private final int minutes;

    public AlertResponseService(AlertResponseMapper mapper,
            @Value("${ZZYL_ALERT_CLAIM_MINUTES:10}") int minutes)
    {
        this.mapper = mapper;
        this.minutes = minutes;
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void track(AlertChange change)
    {
        // 与新报警一起提交。补判读数可能迟到，接单时限从员工实际能看到的创建时刻开始。
        if (minutes > 0 && change.getNotifyType() == AlertChange.CREATED)
            mapper.start(change.getRecord().getId(), minutes);
    }

    public List<Long> due(LocalDateTime now)
    {
        return mapper.due(now);
    }

    @Transactional
    public AlertNotice escalate(Long id, LocalDateTime now)
    {
        // 和接单竞争同一条报警，只向原收件人中的在用管理员升级。
        AlertNotice notice = mapper.lockDue(id, now);
        if (notice == null || mapper.markEscalated(id, now) != 1) return null;
        notice.setNotifyType(AlertChange.ESCALATED);
        mapper.replacePending(id, notice.getUserId());
        mapper.enqueue(notice, now.plusMinutes(1));
        return notice;
    }

    public List<AlertResponseDay> summary(Long user, int days)
    {
        if (days != 7 && days != 30) throw new ServiceException("请选择近 7 天或近 30 天查询。");
        LocalDateTime now = LocalDateTime.now(IotTime.ZONE);
        return mapper.daily(user, now.toLocalDate().minusDays(days - 1L).atStartOfDay(), now);
    }
}
