package com.zzyl.nursing.iot.mapper;

import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Param;

public interface AlertResponseMapper
{
    void start(@Param("id") Long id, @Param("minutes") int minutes);

    List<Long> due(@Param("now") LocalDateTime now);
}
