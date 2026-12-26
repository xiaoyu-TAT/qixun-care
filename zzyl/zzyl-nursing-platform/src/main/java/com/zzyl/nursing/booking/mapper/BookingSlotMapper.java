package com.zzyl.nursing.booking.mapper;

import com.zzyl.nursing.booking.VisitSlot;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Param;

public interface BookingSlotMapper
{
    List<VisitSlot> day(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);
    void add(@Param("slot") VisitSlot slot, @Param("user") Long user);
    int edit(@Param("slot") VisitSlot slot, @Param("user") Long user);
}
