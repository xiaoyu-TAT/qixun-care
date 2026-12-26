package com.zzyl.nursing.insights.metrics;

import com.zzyl.common.exception.ServiceException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import lombok.Getter;

@Getter
public final class MetricWindow
{
    private final LocalDateTime start;
    private final LocalDateTime now;
    private final int days;

    public MetricWindow(int days, LocalDateTime now)
    {
        if (days != 7 && days != 30)
            throw new ServiceException("请选择最近 7 天或最近 30 天。");
        this.days = days;
        this.now = now;
        this.start = now.toLocalDate().minusDays(days - 1L).atStartOfDay();
    }

    public static LocalDateTime now()
    {
        return LocalDateTime.now(ZoneId.of("Asia/Shanghai"));
    }
}
