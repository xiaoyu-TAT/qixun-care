package com.zzyl.nursing.booking.mapper;

import java.time.LocalDateTime;
import org.apache.ibatis.annotations.Param;

public interface BookingMemberMapper
{
    Long lock(@Param("member") Long member);
    Long lockStay(@Param("member") Long member, @Param("link") Long link,
                  @Param("elder") Long elder, @Param("now") LocalDateTime now,
                  @Param("planned") LocalDateTime planned);
}
