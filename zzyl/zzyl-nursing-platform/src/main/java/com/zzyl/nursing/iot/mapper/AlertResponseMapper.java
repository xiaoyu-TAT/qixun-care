package com.zzyl.nursing.iot.mapper;

import com.zzyl.nursing.iot.AlertResponseDay;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Param;

public interface AlertResponseMapper
{
    void start(@Param("id") Long id, @Param("minutes") int minutes);

    List<Long> due(@Param("now") LocalDateTime now);

    List<AlertResponseDay> daily(@Param("user") Long user, @Param("since") LocalDateTime since,
                                 @Param("now") LocalDateTime now);
}
