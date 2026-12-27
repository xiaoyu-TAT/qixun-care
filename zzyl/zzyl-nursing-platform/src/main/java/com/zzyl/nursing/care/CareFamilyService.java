package com.zzyl.nursing.care;

import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.care.mapper.CareFamilyMapper;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 在家属可查看的入住范围内分页查询执行结果，按日汇总护理和手表数据。
 *
 * @author zzyl
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class CareFamilyService
{
    private static final int PAGE_SIZE = 10;
    private static final int MAX_FEEDBACK_PAGE = 100_000;
    private static final int WEEKLY_REPORT_DAYS = 7;

    private final CareFamilyMapper mapper;

    @Value
    public static class FeedbackPage
    {
        List<CareFamilyMapper.Feedback> records;
        boolean hasMore;
    }

    public FeedbackPage feedback(Long member, Long link, LocalDate day, int page, LocalDateTime now)
    {
        if (page < 1 || page > MAX_FEEDBACK_PAGE || isFutureDay(day, now))
        {
            throw new ServiceException("请选择今天或之前的日期，从第一页重新查询。");
        }
        var scope = scope(member, link, now);
        LocalDateTime from = day == null ? scope.getSince() : day.atStartOfDay();
        LocalDateTime until = (day == null ? now.toLocalDate() : day).plusDays(1).atStartOfDay();
        var rows = mapper.feedback(scope, from, until, now, (page - 1) * PAGE_SIZE, PAGE_SIZE + 1);
        return new FeedbackPage(rows.subList(0, Math.min(rows.size(), PAGE_SIZE)), rows.size() > PAGE_SIZE);
    }

    private static boolean isFutureDay(LocalDate day, LocalDateTime now)
    {
        return day != null && day.isAfter(now.toLocalDate());
    }

    @Value
    public static class Week
    {
        List<CareFamilyMapper.Day> days;
        int completed;
        int abnormal;
        boolean hasEarlier;
    }

    public Week week(Long member, Long link, LocalDate end, LocalDateTime now)
    {
        var scope = scope(member, link, now);
        LocalDate last = end == null ? now.toLocalDate() : end;
        LocalDate firstDay = scope.getSince().toLocalDate();
        if (last.isAfter(now.toLocalDate()) || last.isBefore(firstDay))
        {
            throw new ServiceException("请在当前入住期间内选择周报结束日期。");
        }
        LocalDateTime from = last.minusDays(WEEKLY_REPORT_DAYS - 1).atStartOfDay();
        LocalDateTime until = last.plusDays(1).atStartOfDay();
        var days = new LinkedHashMap<LocalDate, CareFamilyMapper.Day>();
        for (int i = 0; i < WEEKLY_REPORT_DAYS; i++)
        {
            var day = new CareFamilyMapper.Day();
            day.setDay(from.toLocalDate().plusDays(i));
            day.setActive(!day.getDay().isBefore(firstDay));
            days.put(day.getDay(), day);
        }
        int completed = 0;
        int abnormal = 0;
        for (var row : mapper.careTotals(scope, from, until, now))
        {
            var day = days.get(row.getDay());
            day.setCompleted(row.getCompleted());
            day.setAbnormal(row.getAbnormal());
            completed += row.getCompleted();
            abnormal += row.getAbnormal();
        }
        for (var row : mapper.watchAverages(scope, from, until, now))
        {
            var day = days.get(row.getDay());
            day.setHeartRate(row.getHeartRate());
            day.setTemperature(row.getTemperature());
            day.setOxygen(row.getOxygen());
        }
        return new Week(new ArrayList<>(days.values()), completed, abnormal, firstDay.isBefore(from.toLocalDate()));
    }

    private CareFamilyMapper.Scope scope(Long member, Long link, LocalDateTime now)
    {
        var scope = mapper.scope(member, link, now);
        if (scope == null)
        {
            throw new ServiceException("你没有查看该家人护理记录的权限，请返回家人列表核对绑定和入住状态。", 403);
        }
        return scope;
    }
}
