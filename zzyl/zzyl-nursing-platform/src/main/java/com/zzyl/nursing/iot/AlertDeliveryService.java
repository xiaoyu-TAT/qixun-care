package com.zzyl.nursing.iot;

import com.zzyl.nursing.iot.mapper.AlertDeliveryMapper;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Service
@RequiredArgsConstructor
public class AlertDeliveryService
{
    private final AlertDeliveryMapper mapper;

    public List<AlertNotice> pending(Long user)
    {
        return mapper.pending(user);
    }

    public void acknowledge(Long user, List<Long> ids)
    {
        mapper.acknowledge(user, ids);
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void capture(AlertChange change)
    {
        Long id = change.getRecord().getId();
        // 只保存提醒的接收关系。接单和办结刷新列表，不再弹出旧提醒。
        if (change.getNotifyType() == AlertChange.CREATED)
            mapper.enqueue(id, AlertChange.CREATED);
        else if (change.getNotifyType() == AlertChange.CLAIMED || change.getNotifyType() == AlertChange.RESOLVED)
            mapper.cancel(id);
    }
}
