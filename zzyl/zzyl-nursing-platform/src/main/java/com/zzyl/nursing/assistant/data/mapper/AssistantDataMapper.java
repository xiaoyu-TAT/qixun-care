package com.zzyl.nursing.assistant.data.mapper;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Param;

/** 只读取工作流需要的字段，证件号仅在数据库内用于关联。 */
public interface AssistantDataMapper
{
    List<Map<String, Object>> visits(@Param("start") LocalDate start, @Param("end") LocalDate end,
                                     @Param("limit") int limit);

    List<Map<String, Object>> candidates(@Param("id") Long id, @Param("name") String name,
                                         @Param("limit") int limit);

    Map<String, Object> basic(@Param("id") Long id, @Param("today") LocalDate today);

    Map<String, Object> health(@Param("id") Long id);
}
