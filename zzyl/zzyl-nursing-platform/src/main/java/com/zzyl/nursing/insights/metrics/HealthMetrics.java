package com.zzyl.nursing.insights.metrics;

import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.insights.metrics.mapper.InsightMetricsMapper;
import com.zzyl.nursing.insights.metrics.mapper.InsightMetricsMapper.Reading;
import com.zzyl.nursing.insights.metrics.mapper.InsightMetricsMapper.Resident;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

/**
 * 按当前入住和手表绑定范围汇总健康读数，保留没有采样的日期。
 *
 * @author zzyl
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class HealthMetrics
{
    private static final List<String> WATCH_INDICATORS = List.of("HeartRate", "xueyang", "BodyTemp");
    private final InsightMetricsMapper mapper;

    @Value
    public static class Point
    {
        LocalDate day;
        long samples;
        BigDecimal average;
    }

    @Value
    public static class Indicator
    {
        String key;
        long samples;
        int validDays;
        int missingDays;
        BigDecimal average;
        List<Point> days;
    }

    @Value
    public static class Report
    {
        boolean hasWatch;
        int eligibleDays;
        LocalDateTime since;
        LocalDateTime asOf;
        List<Indicator> indicators;
    }

    public List<Resident> residents(Long user, boolean manager, LocalDateTime now)
    {
        return mapper.residents(user, manager, null, now, now.getHour() / 8);
    }

    public Report report(Long user, boolean manager, Long checkInId, MetricWindow window)
    {
        LocalDateTime now = window.getNow();
        var allowed = mapper.residents(user, manager, checkInId, now, now.getHour() / 8);
        if (checkInId == null || allowed.isEmpty())
        {
            throw new ServiceException("你没有查看该长者健康趋势的权限，请核对当前入住和护理分工。", 403);
        }
        Resident scope = allowed.get(0);
        int eligibleDays = 0;
        LocalDateTime since = null;
        List<Reading> rows = List.of();
        if (scope.getSince() != null && !scope.getSince().isAfter(now))
        {
            since = scope.getSince().isAfter(window.getStart()) ? scope.getSince() : window.getStart();
            eligibleDays = 1 + (int) ChronoUnit.DAYS.between(since.toLocalDate(), now.toLocalDate());
            rows = mapper.readings(scope, since, now);
        }
        var indicators = new ArrayList<Indicator>(WATCH_INDICATORS.size());
        for (String key : WATCH_INDICATORS)
        {
            indicators.add(indicator(key, rows, window, eligibleDays));
        }
        return new Report(scope.getDeviceId() != null, eligibleDays, since, now, indicators);
    }

    private static Indicator indicator(String key, List<Reading> rows, MetricWindow window, int eligibleDays)
    {
        long samples = 0;
        BigDecimal total = BigDecimal.ZERO;
        Map<LocalDate, Point> points = CollectionUtils.newHashMap(window.getDays());
        for (Reading row : rows)
        {
            if (!key.equals(row.getIndicator()))
            {
                continue;
            }
            samples += row.getSamples();
            total = total.add(row.getTotal());
            points.put(row.getDay(), new Point(row.getDay(), row.getSamples(), average(row.getTotal(), row.getSamples())));
        }
        var days = new ArrayList<Point>(window.getDays());
        for (int i = 0; i < window.getDays(); i++)
        {
            LocalDate day = window.getStart().toLocalDate().plusDays(i);
            days.add(points.getOrDefault(day, new Point(day, 0, null)));
        }
        // 整段均值按原始样本数加权，避免一天一次的读数与一天多次的读数权重相同。
        return new Indicator(key, samples, points.size(), eligibleDays - points.size(), average(total, samples), days);
    }

    private static BigDecimal average(BigDecimal total, long count)
    {
        return count == 0 ? null : total.divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP);
    }
}
