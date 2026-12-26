package com.zzyl.nursing.iot.mapper;

import com.zzyl.nursing.iot.AlertNotice;
import java.util.List;
import org.apache.ibatis.annotations.Param;

public interface AlertDeliveryMapper
{
    int enqueue(@Param("alert") Long alert, @Param("kind") int kind);

    void cancel(@Param("alert") Long alert);

    List<AlertNotice> pending(@Param("user") Long user);

    int acknowledge(@Param("user") Long user, @Param("ids") List<Long> ids);
}
