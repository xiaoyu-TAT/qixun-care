package com.zzyl.nursing.iot.mapper;

import org.apache.ibatis.annotations.Param;

public interface AlertDeliveryMapper
{
    int enqueue(@Param("alert") Long alert, @Param("kind") int kind);

    void cancel(@Param("alert") Long alert);
}
