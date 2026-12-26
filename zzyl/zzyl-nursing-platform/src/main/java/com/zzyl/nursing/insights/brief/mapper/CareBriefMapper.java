package com.zzyl.nursing.insights.brief.mapper;

import com.zzyl.nursing.insights.brief.BriefWindow;
import java.time.LocalDateTime;
import java.util.List;
import lombok.Data;
import org.apache.ibatis.annotations.Param;

public interface CareBriefMapper
{
    @Data
    class Counts
    {
        private long done;
        private long abnormal;
        private long late;
        private long waiting;
        private long overdue;
        private long unassigned;
        private long transferring;
        private long carried;
        private long upcoming;
    }

    @Data
    class Resident
    {
        private Long checkInId;
        private String elderName;
        private String bedNumber;
    }

    @Data
    class Evidence
    {
        private Long id;
        private String elderName;
        private String bedNumber;
        private String projectName;
        private LocalDateTime scheduledAt;
        private LocalDateTime dueAt;
        private LocalDateTime executedAt;
        private int status;
        private boolean overdue;
        private boolean transferring;
        private boolean unassigned;
        private boolean late;
    }

    List<Resident> residents(@Param("window") BriefWindow window, @Param("user") Long user, @Param("manager") boolean manager);
    Counts counts(@Param("window") BriefWindow window, @Param("user") Long user, @Param("manager") boolean manager);
    List<Evidence> sources(@Param("window") BriefWindow window, @Param("user") Long user, @Param("manager") boolean manager);
}
