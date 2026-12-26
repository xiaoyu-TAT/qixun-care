package com.zzyl.nursing.care.mapper;

import java.time.LocalDateTime;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import org.apache.ibatis.annotations.Param;

public interface CareFamilyMapper
{
    @Getter
    @Setter
    class Scope
    {
        private Long stayId;
        private Long elderId;
        private LocalDateTime since;
    }

    @Getter
    @Setter
    class Feedback
    {
        private String projectName;
        private LocalDateTime scheduledAt;
        private LocalDateTime executedAt;
        private int status;
    }

    Scope scope(@Param("member") Long member, @Param("link") Long link, @Param("now") LocalDateTime now);

    List<Feedback> feedback(@Param("scope") Scope scope, @Param("from") LocalDateTime from,
                            @Param("until") LocalDateTime until, @Param("now") LocalDateTime now,
                            @Param("offset") int offset, @Param("size") int size);
}
