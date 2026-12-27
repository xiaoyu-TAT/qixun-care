package com.zzyl.nursing.booking.mapper;

import com.zzyl.nursing.booking.ReservationForm;
import com.zzyl.nursing.booking.ReservationQuery;
import com.zzyl.nursing.booking.ReservationView;
import com.zzyl.nursing.booking.VisitSlot;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Param;

public interface BookingReservationMapper
{
    VisitSlot lockSlot(@Param("type") Integer type, @Param("time") LocalDateTime time);
    int cancellations(@Param("member") Long member, @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);
    boolean occupied(@Param("member") Long member, @Param("slot") Long slot);
    int take(@Param("slot") Long slot, @Param("now") LocalDateTime now);
    int add(@Param("form") ReservationForm form, @Param("member") Long member,
            @Param("slot") Long slot, @Param("stay") Long stay, @Param("tail") String tail);

    List<ReservationView> list(@Param("query") ReservationQuery query, @Param("member") Long member,
                               @Param("start") LocalDateTime start, @Param("end") LocalDateTime end,
                               @Param("now") LocalDateTime now);
    Long lockOwned(@Param("member") Long member, @Param("id") Long id);
    int cancel(@Param("member") Long member, @Param("id") Long id, @Param("now") LocalDateTime now);
    int release(@Param("slot") Long slot);
    int complete(@Param("id") Long id, @Param("user") Long user, @Param("now") LocalDateTime now);
}
