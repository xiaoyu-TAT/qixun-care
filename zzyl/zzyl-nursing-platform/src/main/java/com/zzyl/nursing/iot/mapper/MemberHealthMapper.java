package com.zzyl.nursing.iot.mapper;

import com.zzyl.nursing.iot.*;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Param;

public interface MemberHealthMapper
{
    int bind(@Param("member") Long member, @Param("form") FamilyBinding form);
    int unbind(@Param("member") Long member, @Param("id") Long id);
    List<MemberElder> family(@Param("member") Long member);
    HealthScope scope(@Param("member") Long member, @Param("iotId") String iotId);
    List<PropertyReading> properties(@Param("scope") HealthScope scope);
    List<HealthPoint> statistics(@Param("scope") HealthScope scope, @Param("function") String function,
        @Param("from") LocalDateTime from, @Param("to") LocalDateTime to, @Param("week") boolean week);
    List<AlertRecord> alerts(@Param("scope") HealthScope scope, @Param("function") String function,
        @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);
}
