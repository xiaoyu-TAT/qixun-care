package com.zzyl.nursing.insights.metrics;

import com.zzyl.common.exception.ServiceException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import lombok.Getter;

/**
 * 以院内日期为准，计算含当天的健康与运营统计时段。
 *
 * @author zzyl
 */
@Getter
public final class MetricWindow
{
    private static final int WEEK_DAYS = 7;
    private static final int MONTH_DAYS = 30;

    private final LocalDateTime start;
    private final LocalDateTime now;
    private final int days;

    public MetricWindow(int days, LocalDateTime now)
    {
        if (days != WEEK_DAYS && days != MONTH_DAYS)
        {
            throw new ServiceException("请选择最近 7 天或最近 30 天。");
        }
        this.days = days;
        this.now = now;
        this.start = now.toLocalDate().minusDays(days - 1L).atStartOfDay();
    }

    public static LocalDateTime now()
    {
        return LocalDateTime.now(ZoneId.of("Asia/Shanghai"));
    }
}
