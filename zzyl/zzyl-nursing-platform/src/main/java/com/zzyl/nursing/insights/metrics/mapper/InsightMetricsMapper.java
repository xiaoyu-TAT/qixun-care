package com.zzyl.nursing.insights.metrics.mapper;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.zzyl.nursing.insights.metrics.MetricWindow;
import com.zzyl.nursing.insights.metrics.OperationsMetrics.Beds;
import com.zzyl.nursing.insights.metrics.OperationsMetrics.Day;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import org.apache.ibatis.annotations.Param;

public interface InsightMetricsMapper
{
    @Getter
    @Setter
    class Resident
    {
        private Long checkInId;
        private String elderName;
        private String bedNumber;
        @JsonIgnore private Long elderId;
        @JsonIgnore private Long deviceId;
        @JsonIgnore private Integer bindingVersion;
        @JsonIgnore private LocalDateTime since;
    }

    @Getter
    @Setter
    class Reading
    {
        private LocalDate day;
        private String indicator;
        private long samples;
        private BigDecimal total;
    }

    List<Resident> residents(@Param("user") Long user, @Param("manager") boolean manager,
                             @Param("id") Long id, @Param("now") LocalDateTime now, @Param("shift") int shift);
    List<Reading> readings(@Param("scope") Resident scope, @Param("start") LocalDateTime start,
                           @Param("now") LocalDateTime now);

    Beds beds();
    List<Day> admissions(MetricWindow window);
    List<Day> tasks(MetricWindow window);
    List<Day> alerts(MetricWindow window);
    List<Day> visits(MetricWindow window);
    List<Day> orders(MetricWindow window);
    List<Day> bills(MetricWindow window);
}
