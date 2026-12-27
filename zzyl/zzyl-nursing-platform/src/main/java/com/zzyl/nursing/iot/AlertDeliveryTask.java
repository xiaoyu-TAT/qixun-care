package com.zzyl.nursing.iot;

import com.zzyl.common.utils.JobMetrics;
import com.zzyl.nursing.iot.mapper.AlertDeliveryMapper;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 按轮次调度接单超时升级、处理超时跟进和到期提醒重试。
 *
 * @author zzyl
 */
@Component("alertDeliveryTask")
@RequiredArgsConstructor
@Slf4j
public class AlertDeliveryTask
{
    private final AlertDeliveryMapper mapper;
    private final AlertDeliveryService service;
    private final AlertSocket socket;
    private final AlertResponseService response;

    private final AlertDutyService duty;

    public void dispatch()
    {
        LocalDateTime now = LocalDateTime.now(IotTime.ZONE);
        for (Long id : response.due(now))
        {
            try
            {
                AlertNotice notice = response.escalate(id, now);
                if (notice != null)
                {
                    socket.retry(notice);
                }
            }
            catch (RuntimeException e)
            {
                JobMetrics.itemFailed();
                log.warn("S 报警升级中断，编号={}，异常类型={}", id, e.getClass().getSimpleName());
            }
        }
        for (Long id : duty.due(now))
        {
            try
            {
                duty.follow(id, now);
            }
            catch (RuntimeException e)
            {
                JobMetrics.itemFailed();
                log.warn("S 报警处理超时跟进中断，编号={}，异常类型={}", id, e.getClass().getSimpleName());
            }
        }
        for (AlertNotice candidate : mapper.due(now))
        {
            try
            {
                AlertNotice notice = service.reserve(candidate, now);
                if (notice != null)
                {
                    socket.retry(notice);
                }
            }
            catch (RuntimeException e)
            {
                JobMetrics.itemFailed();
                log.warn("S 报警提醒重试中断，编号={}，异常类型={}", candidate.getId(), e.getClass().getSimpleName());
            }
        }
    }
}
