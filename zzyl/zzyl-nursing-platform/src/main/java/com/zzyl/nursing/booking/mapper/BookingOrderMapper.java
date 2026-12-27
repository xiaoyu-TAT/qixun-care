package com.zzyl.nursing.booking.mapper;

import com.zzyl.nursing.booking.BillQuery;
import com.zzyl.nursing.booking.BillView;
import com.zzyl.nursing.booking.CareOrder;
import com.zzyl.nursing.booking.OrderQuery;
import com.zzyl.nursing.booking.OrderView;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Param;

/**
 * 查询护理项目报价，保存订单快照、履约记录和家属账单。
 *
 * @author zzyl
 */
public interface BookingOrderMapper
{
    /**
     * 按会员与请求标识查找已提交的订单，供重试时比对原始快照。
     *
     * @param member 订单所属会员编号
     * @param requestId 提交订单的幂等请求标识
     * @return 已提交的订单快照，首次提交时返回 {@code null}
     */
    CareOrder previous(@Param("member") Long member, @Param("requestId") String requestId);

    /**
     * 锁定已上架且定价有效的护理项目，读取当前报价和长者姓名。
     *
     * @param project 护理项目编号
     * @param elder 接受护理的长者编号
     * @return 项目与长者的报价信息，无可用报价时返回 {@code null}
     */
    CareOrder project(@Param("project") Long project, @Param("elder") Long elder);

    /**
     * 检查同一次入住在指定时间是否已有相同项目的待服务或服务中订单。
     *
     * @param stay 本次入住编号
     * @param project 护理项目编号
     * @param time 期望服务时间
     * @return 锁定的冲突订单编号，无冲突时返回 {@code null}
     */
    Long pending(@Param("stay") Long stay, @Param("project") Long project, @Param("time") LocalDateTime time);

    /**
     * 保存待服务订单并将生成的订单编号回填至订单快照。
     *
     * @param member 提交订单的会员编号
     * @param requestId 本次下单的幂等请求标识
     * @param record 服务端复核后的入住、项目和费用快照
     * @param now 订单创建时间
     * @return 新增的订单数
     */
    int insert(@Param("member") Long member, @Param("requestId") String requestId,
               @Param("record") CareOrder record, @Param("now") LocalDateTime now);

    /**
     * 按状态查询会员本人提交的订单，关联失效时隐藏长者和服务详情。
     *
     * @param member 下单会员编号
     * @param query 订单状态筛选条件
     * @param now 用于核对当前家属授权的时刻
     * @return 按订单编号倒序排列的本人订单
     */
    List<OrderView> memberList(@Param("member") Long member, @Param("query") OrderQuery query,
                               @Param("now") LocalDateTime now);

    /**
     * 读取会员本人订单的履约记录并判断能否评价。
     *
     * @param member 当前会员编号
     * @param id 护理订单编号
     * @param now 用于判断家属授权是否仍然有效的时刻
     * @return 订单详情，订单不存在或不属于该会员时返回 {@code null}
     */
    OrderView memberOrder(@Param("member") Long member, @Param("id") Long id, @Param("now") LocalDateTime now);

    /**
     * 由会员取消本人提交的待服务订单。
     *
     * @param member 发起取消的会员编号
     * @param id 护理订单编号
     * @param now 取消时间
     * @return 成功取消的本人订单数
     */
    int cancelOwn(@Param("member") Long member, @Param("id") Long id, @Param("now") LocalDateTime now);

    /**
     * 仅在家属关联有效时，为会员本人已完成且未评价的订单登记评价。
     *
     * @param member 提交评价的会员编号
     * @param id 护理订单编号
     * @param rating 本次服务的整数评分
     * @param note 会员填写的可选评价内容
     * @param now 提交评价的时刻
     * @return 成功登记评价的订单数
     */
    int review(@Param("member") Long member, @Param("id") Long id, @Param("rating") int rating,
               @Param("note") String note, @Param("now") LocalDateTime now);

    /**
     * 按状态和服务时段查询管理端订单，计算当前员工能否开始或完成服务。
     *
     * @param query 订单状态筛选条件
     * @param start 期望服务时间的下界，包含该时刻，未指定时不限日期
     * @param end 期望服务时间的上界，不含该时刻
     * @param user 当前员工编号
     * @param now 核验服务时间及家属授权的时刻
     * @return 按服务时间和订单编号排序的履约及账单信息
     */
    List<OrderView> staffList(@Param("query") OrderQuery query, @Param("start") LocalDateTime start,
                              @Param("end") LocalDateTime end, @Param("user") Long user,
                              @Param("now") LocalDateTime now);

    /**
     * 对已到服务时间且家属授权有效的待服务订单登记服务人。
     *
     * @param id 护理订单编号
     * @param user 开始护理服务的员工编号
     * @param now 实际开始时间
     * @return 转为服务中的订单数
     */
    int start(@Param("id") Long id, @Param("user") Long user, @Param("now") LocalDateTime now);

    /**
     * 中止进行中的护理服务并保留原因，家属关联失效后仍可登记。
     *
     * @param id 护理订单编号
     * @param user 登记中止的员工编号
     * @param reason 服务中止原因
     * @param now 实际中止时间
     * @return 成功中止的订单数
     */
    int abort(@Param("id") Long id, @Param("user") Long user, @Param("reason") String reason,
              @Param("now") LocalDateTime now);

    /**
     * 核对家属授权，仅允许开始服务的员工登记完成记录。
     *
     * @param id 护理订单编号
     * @param user 完成服务的员工编号
     * @param note 本次护理服务记录
     * @param now 实际完成时间
     * @return 从服务中转为已完成的订单数
     */
    int complete(@Param("id") Long id, @Param("user") Long user, @Param("note") String note,
                 @Param("now") LocalDateTime now);

    /**
     * 按已完成订单的原始金额生成核对账单。
     *
     * @param id 已完成的护理订单编号
     * @param now 账单创建时间
     * @return 生成的账单数
     */
    int createBill(@Param("id") Long id, @Param("now") LocalDateTime now);

    /**
     * 由员工取消尚未开始的订单，并记录取消人。
     *
     * @param id 护理订单编号
     * @param user 取消订单的员工编号
     * @param now 取消时间
     * @return 成功取消的待服务订单数
     */
    int cancelPending(@Param("id") Long id, @Param("user") Long user, @Param("now") LocalDateTime now);

    /**
     * 按成账时间、长者和核对状态筛选会员本人的护理账单。
     *
     * @param member 下单会员编号
     * @param query 家属选择的账单筛选条件
     * @param start 成账月份首日零点，包含该时刻，未指定时不限月份
     * @param end 次月首日零点，不含该时刻
     * @param now 判断长者及服务详情是否可见的时刻
     * @return 按账单编号倒序排列的本人账单
     */
    List<BillView> bills(@Param("member") Long member, @Param("query") BillQuery query,
                         @Param("start") LocalDateTime start, @Param("end") LocalDateTime end,
                         @Param("now") LocalDateTime now);

    /**
     * 读取会员本人已完成订单的账单，按当前授权展示长者及服务记录。
     *
     * @param member 下单会员编号
     * @param id 护理账单编号
     * @param now 判断家属授权是否有效的时刻
     * @return 账单详情，无匹配的本人账单时返回 {@code null}
     */
    BillView bill(@Param("member") Long member, @Param("id") Long id, @Param("now") LocalDateTime now);

    /**
     * 核对会员本人已完成订单的账单。仅记录首次核对时间，不涉及付款。
     *
     * @param member 核对账单的会员编号
     * @param id 护理账单编号
     * @param now 核对时间
     * @return 本次成功确认的账单数
     */
    int confirmBill(@Param("member") Long member, @Param("id") Long id, @Param("now") LocalDateTime now);
}
