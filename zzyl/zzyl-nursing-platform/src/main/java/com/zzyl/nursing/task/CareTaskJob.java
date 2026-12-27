package com.zzyl.nursing.task;

import com.zzyl.common.utils.JobMetrics;
import com.zzyl.nursing.care.CarePlanner;
import com.zzyl.nursing.care.mapper.CareTaskMapper;
import java.time.LocalDateTime;
import java.time.ZoneId;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component("careTaskJob")
@RequiredArgsConstructor
@Slf4j
public class CareTaskJob
{
    private final CareTaskMapper tasks;
    private final CarePlanner planner;

    public void run()
    {
        CarePlanner.Result result = refresh();
        if (!result.getInvalid().isEmpty())
            log.warn("U 护理计划时点待核对，明细数={}", result.getInvalid().size());
    }

    public CarePlanner.Result refresh()
    {
        LocalDateTime now = LocalDateTime.now(ZoneId.of("Asia/Shanghai"));
        CarePlanner.Result result = new CarePlanner.Result();
        for (Long id : tasks.stays(now))
        {
            try
            {
                result.add(planner.generate(id, now));
            }
            catch (RuntimeException e)
            {
                JobMetrics.itemFailed();
                result.failedStay();
                log.error("S 护理任务生成失败，异常类型={}", e.getClass().getSimpleName());
            }
        }
        return result;
    }
}
