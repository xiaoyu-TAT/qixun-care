package com.zzyl.nursing.iot;

import com.zzyl.nursing.iot.mapper.AlertResponseMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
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
}
