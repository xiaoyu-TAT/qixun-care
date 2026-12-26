package com.zzyl.nursing.booking.mapper;

import com.zzyl.nursing.booking.ReservationForm;
import java.time.LocalDateTime;
import org.apache.ibatis.annotations.Param;

public interface BookingReservationMapper
{
    Long lockSlot(@Param("type") Integer type, @Param("time") LocalDateTime time);
    int cancellations(@Param("member") Long member, @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);
    boolean occupied(@Param("member") Long member, @Param("slot") Long slot);
    int take(@Param("slot") Long slot, @Param("now") LocalDateTime now);
    int add(@Param("form") ReservationForm form, @Param("member") Long member,
            @Param("slot") Long slot, @Param("stay") Long stay, @Param("tail") String tail);
}
