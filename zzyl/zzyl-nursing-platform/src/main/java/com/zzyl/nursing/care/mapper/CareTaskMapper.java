package com.zzyl.nursing.care.mapper;

import com.zzyl.nursing.care.CareTask;
import java.time.LocalDateTime;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import org.apache.ibatis.annotations.Param;

public interface CareTaskMapper
{
    @Getter
    @Setter
    class Stay
    {
        private Long elderId;
        private LocalDateTime startDate;
        private LocalDateTime effectiveFrom;
        private LocalDateTime effectiveUntil;
    }

    @Getter
    @Setter
    class Item
    {
        private Long planId;
        private String planName;
        private Long projectId;
        private String projectName;
        private int cycle;
        private int frequency;
        private String expression;
        private LocalDateTime changedAt;
    }

    List<Long> stays(@Param("now") LocalDateTime now);
    Long lockStay(@Param("id") Long id);
    Stay activeStay(@Param("id") Long id, @Param("now") LocalDateTime now);
    List<Item> plans(@Param("id") Long id);
    List<Long> scheduled(@Param("id") Long id, @Param("start") LocalDateTime start, @Param("end") LocalDateTime end);
    int insert(CareTask task);
    int stopTransfers(@Param("id") Long id, @Param("now") LocalDateTime now);
    int voidOpen(@Param("id") Long id);
}
