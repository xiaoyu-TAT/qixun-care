package com.zzyl.nursing.booking.mapper;

import com.zzyl.nursing.booking.ReservationForm;
import com.zzyl.nursing.booking.ReservationQuery;
import com.zzyl.nursing.booking.ReservationView;
import com.zzyl.nursing.booking.VisitSlot;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Param;

/**
 * 维护到访预约与时段占用数，并按会员或到访日期查询记录。
 *
 * @author zzyl
 */
public interface BookingReservationMapper
{
    /**
     * 按到访类型和时间锁定时段，供预约前复核余量。
     *
     * @param type 到访类型，区分参观和探访
     * @param time 到访时段的开始时间
     * @return 时段编号、开放状态和名额占用情况，未配置时返回 {@code null}
     */
    VisitSlot lockSlot(@Param("type") Integer type, @Param("time") LocalDateTime time);

    /**
     * 按实际取消时间统计会员的取消次数。
     *
     * @param member 取消预约的会员编号
     * @param from 统计起点，包含该时刻
     * @param to 统计终点，不含该时刻
     * @return 时间范围内该会员取消预约的次数
     */
    int cancellations(@Param("member") Long member, @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    /**
     * 检查会员是否已在同一时段占有待到访的名额。
     *
     * @param member 预约会员编号
     * @param slot 到访时段编号
     * @return 存在待到访预约时为真
     */
    boolean occupied(@Param("member") Long member, @Param("slot") Long slot);

    /**
     * 仅在时段开放、尚未开始且仍有余量时占用一个名额。
     *
     * @param slot 到访时段编号
     * @param now 判断时段是否已开始的时刻
     * @return 更新的时段数，未占到名额时为零
     */
    int take(@Param("slot") Long slot, @Param("now") LocalDateTime now);

    /**
     * 保存预约。参观时记录填报的家人姓名，探访时关联已核验的入住记录。
     *
     * @param form 预约人、到访类型和到访时间等登记信息
     * @param member 提交预约的会员编号
     * @param slot 已占用名额的时段编号
     * @param stay 探访对应的入住编号，参观时为 {@code null}
     * @param tail 预约人手机号后四位
     * @return 新增的预约记录数
     */
    int add(@Param("form") ReservationForm form, @Param("member") Long member,
            @Param("slot") Long slot, @Param("stay") Long stay, @Param("tail") String tail);

    /**
     * 查询会员本人的预约或指定日期的到访记录，按当前时刻计算过期状态。
     *
     * @param query 到访类型与预约状态筛选条件
     * @param member 家属端的会员编号，管理端传入 {@code null}
     * @param start 管理端查询的到访日期起点，包含该时刻
     * @param end 管理端查询的到访日期终点，不含该时刻
     * @param now 判断预约状态和可用操作的时刻
     * @return 含脱敏手机号、取消和到访确认标记的预约列表
     */
    List<ReservationView> list(@Param("query") ReservationQuery query, @Param("member") Long member,
                               @Param("start") LocalDateTime start, @Param("end") LocalDateTime end,
                               @Param("now") LocalDateTime now);

    /**
     * 锁定会员本人提交的预约，取得取消时需要归还名额的时段。
     *
     * @param member 发起取消的会员编号
     * @param id 预约编号
     * @return 关联时段编号，无匹配记录或未关联时段时返回 {@code null}
     */
    Long lockOwned(@Param("member") Long member, @Param("id") Long id);

    /**
     * 取消会员本人尚未开始的待到访预约，记录实际取消时间。
     *
     * @param member 提交预约的会员编号
     * @param id 预约编号
     * @param now 取消操作的时刻
     * @return 成功取消的预约数
     */
    int cancel(@Param("member") Long member, @Param("id") Long id, @Param("now") LocalDateTime now);

    /**
     * 在已预约人数大于零时归还一个到访名额。
     *
     * @param slot 被取消预约的时段编号
     * @return 更新的时段数，未能归还时为零
     */
    int release(@Param("slot") Long slot);

    /**
     * 在预约时段内登记到访，探访还需核对当前家属关系和入住资格。
     *
     * @param id 预约编号
     * @param user 确认到访的员工编号
     * @param now 确认到访的时刻
     * @return 本次成功确认的预约数
     */
    int complete(@Param("id") Long id, @Param("user") Long user, @Param("now") LocalDateTime now);
}
