package com.zzyl.nursing.booking.mapper;

import com.zzyl.nursing.booking.CareOrder;
import java.time.LocalDateTime;
import org.apache.ibatis.annotations.Param;

public interface BookingOrderMapper
{
    CareOrder previous(@Param("member") Long member, @Param("requestId") String requestId);
    CareOrder project(@Param("project") Long project, @Param("elder") Long elder);
    Long pending(@Param("stay") Long stay, @Param("project") Long project, @Param("time") LocalDateTime time);
    int insert(@Param("member") Long member, @Param("requestId") String requestId,
               @Param("record") CareOrder record, @Param("now") LocalDateTime now);
}
