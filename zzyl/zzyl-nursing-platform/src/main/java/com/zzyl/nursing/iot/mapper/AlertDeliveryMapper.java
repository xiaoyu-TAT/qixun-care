package com.zzyl.nursing.iot.mapper;

import com.zzyl.nursing.iot.AlertNotice;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Param;

public interface AlertDeliveryMapper
{
    int enqueue(@Param("alert") Long alert, @Param("kind") int kind);

    void cancel(@Param("alert") Long alert);

    List<AlertNotice> due(@Param("now") LocalDateTime now);

    int reserve(@Param("notice") AlertNotice notice, @Param("now") LocalDateTime now,
                @Param("next") LocalDateTime next);

    AlertNotice current(@Param("id") Long id);

    void invalidate(@Param("id") Long id);

    List<AlertNotice> pending(@Param("user") Long user);

    List<AlertNotice> failed(@Param("user") Long user);

    int requeue(@Param("user") Long user, @Param("id") Long id);

    int acknowledge(@Param("user") Long user, @Param("ids") List<Long> ids);
}
