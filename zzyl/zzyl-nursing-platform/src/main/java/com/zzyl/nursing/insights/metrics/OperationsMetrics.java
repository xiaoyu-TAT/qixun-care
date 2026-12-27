package com.zzyl.nursing.insights.metrics;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.zzyl.nursing.insights.metrics.mapper.InsightMetricsMapper;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import lombok.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 按日期合并全院各类业务统计，分别计算护理与账单的日均值。
 *
 * @author zzyl
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class OperationsMetrics
{
    private final InsightMetricsMapper mapper;

    @Getter
    @Setter
    public static class Beds
    {
        private long total;
        private long occupied;

        public BigDecimal getOccupancyRate()
        {
            return percentage(occupied, total);
        }
    }

    @Getter
    @Setter
    public static class Day
    {
        private LocalDate day;
        private long admissions;
        private long dueTasks;
        private long completedTasks;
        private long abnormalTasks;
        private long alerts;
        private long responseCount;
        private long responseSeconds;
        private long visits;
        private long completedVisits;
        private long cancelledVisits;
        private long expiredVisits;
        private long orders;
        private long completedOrders;
        private long cancelledOrders;
        private long inServiceOrders;
        private long stoppedOrders;
        private long bills;
        private long confirmedBills;
        @JsonFormat(shape = JsonFormat.Shape.STRING)
        private BigDecimal orderAmount = BigDecimal.ZERO.setScale(2);
        @JsonFormat(shape = JsonFormat.Shape.STRING)
        private BigDecimal billedAmount = BigDecimal.ZERO.setScale(2);
        @JsonFormat(shape = JsonFormat.Shape.STRING)
        private BigDecimal confirmedAmount = BigDecimal.ZERO.setScale(2);

        public BigDecimal getCompletionRate()
        {
            return percentage(completedTasks, dueTasks);
        }

        public BigDecimal getAverageResponseSeconds()
        {
            return divide(BigDecimal.valueOf(responseSeconds), responseCount);
        }

        private void add(Day row)
        {
            admissions += row.admissions;
            dueTasks += row.dueTasks;
            completedTasks += row.completedTasks;
            abnormalTasks += row.abnormalTasks;
            alerts += row.alerts;
            responseCount += row.responseCount;
            responseSeconds += row.responseSeconds;
            visits += row.visits;
            completedVisits += row.completedVisits;
            cancelledVisits += row.cancelledVisits;
            expiredVisits += row.expiredVisits;
            orders += row.orders;
            completedOrders += row.completedOrders;
            cancelledOrders += row.cancelledOrders;
            inServiceOrders += row.inServiceOrders;
            stoppedOrders += row.stoppedOrders;
            bills += row.bills;
            confirmedBills += row.confirmedBills;
            orderAmount = orderAmount.add(row.orderAmount);
            billedAmount = billedAmount.add(row.billedAmount);
            confirmedAmount = confirmedAmount.add(row.confirmedAmount);
        }
    }

    @Value
    public static class Report
    {
        LocalDateTime asOf;
        Beds beds;
        Day total;
        List<Day> days;
        int careDays;
        int billDays;

        public BigDecimal getCompletedPerCareDay()
        {
            return divide(BigDecimal.valueOf(total.getCompletedTasks()), careDays);
        }

        @JsonFormat(shape = JsonFormat.Shape.STRING)
        public BigDecimal getBilledPerBillDay()
        {
            return divide(total.getBilledAmount(), billDays);
        }
    }

    public Report report(MetricWindow window)
    {
        var series = new LinkedHashMap<LocalDate, Day>();
        for (int i = 0; i < window.getDays(); i++)
        {
            var day = new Day();
            day.setDay(window.getStart().toLocalDate().plusDays(i));
            series.put(day.getDay(), day);
        }
        Day total = new Day();
        for (var source : List.of(mapper.admissions(window), mapper.tasks(window), mapper.alerts(window),
                                  mapper.visits(window), mapper.orders(window), mapper.bills(window)))
        {
            for (Day row : source)
            {
                series.get(row.getDay()).add(row);
                total.add(row);
            }
        }
        // 日均只以该类业务有记录的日期为分母。接单时长则以有效接单样本数为分母。
        int careDays = 0;
        int billDays = 0;
        for (Day day : series.values())
        {
            if (day.getDueTasks() > 0)
            {
                careDays++;
            }
            if (day.getBills() > 0)
            {
                billDays++;
            }
        }
        return new Report(window.getNow(), mapper.beds(), total, new ArrayList<>(series.values()), careDays, billDays);
    }

    private static BigDecimal percentage(long count, long total)
    {
        return divide(BigDecimal.valueOf(count).movePointRight(2), total);
    }

    private static BigDecimal divide(BigDecimal value, long denominator)
    {
        return denominator == 0 ? null : value.divide(BigDecimal.valueOf(denominator), 2, RoundingMode.HALF_UP);
    }
}
