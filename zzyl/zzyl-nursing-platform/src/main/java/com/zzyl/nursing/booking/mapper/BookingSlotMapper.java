package com.zzyl.nursing.booking.mapper;

import com.zzyl.nursing.booking.VisitSlot;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Param;

/**
 * 按到访类型和时间维护预约时段的名额及开放状态。
 *
 * @author zzyl
 */
public interface BookingSlotMapper
{
    /**
     * 查询指定日期内各到访类型的时段，包括暂停预约的时段。
     *
     * @param start 当日零点，包含该时刻
     * @param end 次日零点，不含该时刻
     * @return 按到访时间和类型排序的时段配置及占用数
     */
    List<VisitSlot> day(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /**
     * 新增指定到访类型和时间的预约时段。
     *
     * @param slot 新时段的到访类型、时间、容量和开放状态
     * @param user 创建时段的员工编号
     */
    void add(@Param("slot") VisitSlot slot, @Param("user") Long user);

    /**
     * 仅在版本匹配且新容量足以容纳已预约人数时更新时段并递增版本。
     *
     * @param slot 含原版本号和新容量、开放状态的时段配置
     * @param user 调整时段的员工编号
     * @return 更新的时段数，条件不满足时为零
     */
    int edit(@Param("slot") VisitSlot slot, @Param("user") Long user);
}
