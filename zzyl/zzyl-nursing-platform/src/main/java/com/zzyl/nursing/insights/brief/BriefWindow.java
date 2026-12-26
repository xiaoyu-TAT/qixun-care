package com.zzyl.nursing.insights.brief;

import com.zzyl.common.exception.ServiceException;
import java.time.LocalDateTime;
import lombok.Getter;

/** 班次看本班内的执行与尚未完成的交接事项，回顾按实际执行时间统计。 */
@Getter
public final class BriefWindow
{
    private final String period;
    private final Long checkInId;
    private final LocalDateTime now;
    private final LocalDateTime start;
    private final LocalDateTime end;
    private final boolean handover;

    public BriefWindow(String period, Long checkInId, LocalDateTime now)
    {
        if (checkInId != null && checkInId <= 0) throw new ServiceException("请重新选择在住长者。");
        this.period = period;
        this.checkInId = checkInId;
        this.now = now;
        LocalDateTime today = now.toLocalDate().atStartOfDay();
        handover = "shift".equals(period) || "today".equals(period);
        if ("shift".equals(period))
        {
            start = today.plusHours(now.getHour() / 8 * 8L);
            end = start.plusHours(8);
        }
        else if ("today".equals(period) || "week".equals(period) || "month".equals(period))
        {
            start = today.minusDays(handover ? 0 : ("week".equals(period) ? 6 : 29));
            end = today.plusDays(1);
        }
        else throw new ServiceException("请重新选择班次或记录周期。");
    }
}
