package com.zzyl.nursing.task;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.zzyl.common.utils.JobMetrics;
import com.zzyl.nursing.care.CarePlanner;
import com.zzyl.nursing.care.mapper.CareTaskMapper;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 逐次入住生成护理任务，记录最近一次扫描结果和当日失败情况。
 *
 * @author zzyl
 */
@Component("careTaskJob")
@RequiredArgsConstructor
@Slf4j
public class CareTaskJob
{
    private static final ZoneId SHANGHAI = ZoneId.of("Asia/Shanghai");
    private final CareTaskMapper tasks;
    private final CarePlanner planner;
    private volatile Report latest;

    @Value
    public static class Failure
    {
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        LocalDateTime scannedAt;
        Set<Long> failedStayIds;
    }

    @Value
    public static class Report
    {
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        LocalDateTime scannedAt;
        CarePlanner.Result result;
        Failure lastFailure;
    }

    public Report latest()
    {
        return latest;
    }

    public void run()
    {
        LocalDateTime now = LocalDateTime.now(SHANGHAI);
        CarePlanner.Result result;
        try
        {
            result = refresh(now);
        }
        catch (RuntimeException error)
        {
            // 整轮读取失败时不能继续展示上次成功，也不能让 Quartz 误记为成功。
            latest = new Report(now, null, new Failure(now, Set.of()));
            throw error;
        }
        if (!result.getSkipped().isEmpty())
        {
            log.warn("U 护理计划时点待核对，明细数={}", result.getSkipped().size());
        }

        // 每分钟刷新一次，保留当日最近一次失败，避免两次工作台刷新之间漏掉短暂故障。
        Report previous = latest;
        Failure failure = previous == null ? null : previous.getLastFailure();
        if (failure != null && !failure.getScannedAt().toLocalDate().equals(now.toLocalDate()))
        {
            failure = null;
        }
        if (result.getFailed() > 0)
        {
            failure = new Failure(now, Set.copyOf(result.getFailedStayIds()));
        }
        latest = new Report(now, result, failure);
    }

    public CarePlanner.Result refresh()
    {
        return refresh(LocalDateTime.now(SHANGHAI));
    }

    private CarePlanner.Result refresh(LocalDateTime now)
    {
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
                result.getFailedStayIds().add(id);
                log.error("S 护理任务生成失败，异常类型={}", e.getClass().getSimpleName());
            }
        }
        return result;
    }
}
