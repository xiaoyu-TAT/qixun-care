package com.zzyl.nursing.iot.mapper;

import com.zzyl.nursing.iot.AlertResponseDay;
import com.zzyl.nursing.iot.AlertNotice;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Param;

public interface AlertResponseMapper
{
    void start(@Param("id") Long id, @Param("minutes") int minutes);

    List<Long> due(@Param("now") LocalDateTime now);

    AlertNotice lockDue(@Param("id") Long id, @Param("now") LocalDateTime now);

    int markEscalated(@Param("id") Long id, @Param("now") LocalDateTime now);

    void replacePending(@Param("id") Long id, @Param("user") Long user);

    void enqueue(@Param("notice") AlertNotice notice, @Param("next") LocalDateTime next);

    List<AlertResponseDay> daily(@Param("user") Long user, @Param("since") LocalDateTime since,
                                 @Param("now") LocalDateTime now);
}
