package com.zzyl.nursing.insights.brief;

import com.zzyl.common.exception.ServiceException;
import java.time.LocalDateTime;
import lombok.Getter;

/**
 * 班次看本班内的执行与尚未完成的交接事项，回顾按实际执行时间统计。
 *
 * @author zzyl
 */
@Getter
public final class BriefWindow
{
    static final String SHIFT = "shift";
    static final String TODAY = "today";
    static final String MONTH = "month";
    private static final String WEEK = "week";
    private static final String INVALID_CHECK_IN = "请重新选择在住长者。";
    private static final int SHIFT_HOURS = 8;
    private static final int WEEK_DAYS = 7;
    private static final int MONTH_DAYS = 30;

    private final String period;
    private final Long checkInId;
    private final LocalDateTime now;
    private final LocalDateTime start;
    private final LocalDateTime end;
    private final boolean handover;

    public BriefWindow(String period, Long checkInId, LocalDateTime now)
    {
        if (checkInId != null && checkInId <= 0)
        {
            throw new ServiceException(INVALID_CHECK_IN);
        }
        this.period = period;
        this.checkInId = checkInId;
        this.now = now;
        LocalDateTime today = now.toLocalDate().atStartOfDay();
        handover = SHIFT.equals(period) || TODAY.equals(period);
        if (SHIFT.equals(period))
        {
            start = today.plusHours(now.getHour() / SHIFT_HOURS * SHIFT_HOURS);
            end = start.plusHours(SHIFT_HOURS);
        }
        else if (TODAY.equals(period) || WEEK.equals(period) || MONTH.equals(period))
        {
            end = today.plusDays(1);
            start = handover ? today : end.minusDays(WEEK.equals(period) ? WEEK_DAYS : MONTH_DAYS);
        }
        else
        {
            throw new ServiceException("请重新选择班次或记录周期。");
        }
    }
}
