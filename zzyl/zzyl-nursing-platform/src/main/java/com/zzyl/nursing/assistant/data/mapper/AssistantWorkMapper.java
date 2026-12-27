package com.zzyl.nursing.assistant.data.mapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Param;

public interface AssistantWorkMapper
{
    List<Map<String, Object>> tasks(@Param("user") long user, @Param("manager") boolean manager,
        @Param("elder") Long elder, @Param("now") LocalDateTime now, @Param("start") LocalDateTime start,
        @Param("end") LocalDateTime end, @Param("limit") int limit);

    List<Map<String, Object>> alerts(@Param("user") long user, @Param("elder") Long elder, @Param("limit") int limit);

    List<Map<String, Object>> contracts(@Param("elder") Long elder, @Param("now") LocalDateTime now,
        @Param("end") LocalDateTime end, @Param("limit") int limit);
}
