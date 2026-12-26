package com.zzyl.nursing.iot;

import com.zzyl.nursing.iot.mapper.AlertDeliveryMapper;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component("alertDeliveryTask")
@RequiredArgsConstructor
@Slf4j
public class AlertDeliveryTask
{
    private final AlertDeliveryMapper mapper;
    private final AlertDeliveryService service;
    private final AlertSocket socket;

    public void dispatch()
    {
        LocalDateTime now = LocalDateTime.now(IotTime.ZONE);
        for (AlertNotice candidate : mapper.due(now))
        {
            try
            {
                AlertNotice notice = service.reserve(candidate, now);
                if (notice != null) socket.retry(notice);
            }
            catch (RuntimeException e)
            {
                log.warn("S 报警提醒重试中断，编号={}，异常类型={}", candidate.getId(), e.getClass().getSimpleName());
            }
        }
    }
}
