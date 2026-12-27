package com.zzyl.nursing.iot.mapper;

import com.zzyl.nursing.iot.AlertNotice;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Param;

/**
 * 管理报警提醒的投递队列、重试机会与收件回执。
 *
 * @author zzyl
 */
public interface AlertDeliveryMapper
{
    /**
     * 为报警的每位原收件人创建提醒，首次重试安排在一分钟后。
     *
     * @param alert 报警编号
     * @param kind 通知类型
     * @return 新增的投递记录数
     */
    int enqueue(@Param("alert") Long alert, @Param("kind") int kind);

    /**
     * 在接单或办结时取消仍待投递或已耗尽重试次数的提醒。
     *
     * @param alert 报警编号
     */
    void cancel(@Param("alert") Long alert);

    /**
     * 按重试时间和编号选取本轮到期的提醒。
     *
     * @param now 本轮调度时刻
     * @return 最多一百条提醒的编号和已重试次数
     */
    List<AlertNotice> due(@Param("now") LocalDateTime now);

    /**
     * 按候选提醒的重试次数抢占本次投递机会，次数耗尽时标记失败。
     *
     * @param notice 调度时读到的提醒快照
     * @param now 判断是否到期的时刻
     * @param next 下次重试时刻，为空表示本轮转为失败
     * @return 成功更新一条时为 1，已被其他操作处理时为 0
     */
    int reserve(@Param("notice") AlertNotice notice, @Param("now") LocalDateTime now,
                @Param("next") LocalDateTime next);

    /**
     * 复核报警状态、收件关系和账号有效性后读取待投递提醒。
     *
     * @param id 提醒编号
     * @return 当前可投递的提醒，条件不再满足时为空
     */
    AlertNotice current(@Param("id") Long id);

    /**
     * 将仍在等待重试的无效提醒标记为已取消。
     *
     * @param id 提醒编号
     */
    void invalidate(@Param("id") Long id);

    /**
     * 查询本人可以补收的提醒，包含自动重试已耗尽的记录。
     *
     * @param user 当前收件人的用户编号
     * @return 按编号升序排列的前五十条有效提醒
     */
    List<AlertNotice> pending(@Param("user") Long user);

    /**
     * 查询当前用户可见的报警中仍可补发的失败提醒。
     *
     * @param user 查看失败记录的原收件人编号
     * @return 失败提醒及收件人类别，最多一百条
     */
    List<AlertNotice> failed(@Param("user") Long user);

    /**
     * 复核查看人和目标收件人的资格，将失败提醒重新放入投递队列。
     *
     * @param user 申请补发的用户编号
     * @param id 提醒编号
     * @return 成功重置的提醒数
     */
    int requeue(@Param("user") Long user, @Param("id") Long id);

    /**
     * 仅确认指定用户收到的提醒，保留报警的接单状态。
     *
     * @param user 确认收件的用户编号
     * @param ids 本次回执中的提醒编号
     * @return 实际标记为已收件的记录数
     */
    int acknowledge(@Param("user") Long user, @Param("ids") List<Long> ids);
}
