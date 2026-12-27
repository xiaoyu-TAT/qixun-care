package com.zzyl.nursing.booking.mapper;

import com.zzyl.nursing.booking.BillQuery;
import com.zzyl.nursing.booking.BillView;
import com.zzyl.nursing.booking.CareOrder;
import com.zzyl.nursing.booking.OrderQuery;
import com.zzyl.nursing.booking.OrderView;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Param;

public interface BookingOrderMapper
{
    CareOrder previous(@Param("member") Long member, @Param("requestId") String requestId);
    CareOrder project(@Param("project") Long project, @Param("elder") Long elder);
    Long pending(@Param("stay") Long stay, @Param("project") Long project, @Param("time") LocalDateTime time);
    int insert(@Param("member") Long member, @Param("requestId") String requestId,
               @Param("record") CareOrder record, @Param("now") LocalDateTime now);

    List<OrderView> memberList(@Param("member") Long member, @Param("query") OrderQuery query,
                               @Param("now") LocalDateTime now);
    OrderView memberOrder(@Param("member") Long member, @Param("id") Long id, @Param("now") LocalDateTime now);
    int cancelOwn(@Param("member") Long member, @Param("id") Long id, @Param("now") LocalDateTime now);

    int review(@Param("member") Long member, @Param("id") Long id, @Param("rating") int rating,
               @Param("note") String note, @Param("now") LocalDateTime now);

    List<OrderView> staffList(@Param("query") OrderQuery query, @Param("start") LocalDateTime start,
                              @Param("end") LocalDateTime end, @Param("user") Long user,
                              @Param("now") LocalDateTime now);
    int start(@Param("id") Long id, @Param("user") Long user, @Param("now") LocalDateTime now);
    int abort(@Param("id") Long id, @Param("user") Long user, @Param("reason") String reason,
              @Param("now") LocalDateTime now);
    int complete(@Param("id") Long id, @Param("user") Long user, @Param("note") String note,
                 @Param("now") LocalDateTime now);
    int createBill(@Param("id") Long id, @Param("now") LocalDateTime now);
    int cancelPending(@Param("id") Long id, @Param("user") Long user, @Param("now") LocalDateTime now);

    List<BillView> bills(@Param("member") Long member, @Param("query") BillQuery query,
                         @Param("start") LocalDateTime start, @Param("end") LocalDateTime end,
                         @Param("now") LocalDateTime now);
    BillView bill(@Param("member") Long member, @Param("id") Long id, @Param("now") LocalDateTime now);
    int confirmBill(@Param("member") Long member, @Param("id") Long id, @Param("now") LocalDateTime now);
}
