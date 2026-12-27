package com.zzyl.nursing.iot.mapper;

import com.zzyl.nursing.iot.AlertDuty;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Param;

/**
 * 读写报警值班归属、交接事件和处理超时提醒。
 *
 * @author zzyl
 */
public interface AlertDutyMapper
{
    /**
     * 按原收件关系查询值班状态，交接操作可同时锁定报警。
     *
     * @param id 报警编号
     * @param user 当前用户编号
     * @param lock 为真时锁定报警行，为假时同时查询人员姓名
     * @return 当前用户可见的值班信息，无权查看时为空
     */
    AlertDuty read(@Param("id") Long id, @Param("user") Long user, @Param("lock") boolean lock);

    /**
     * 从原收件人中筛选账号有效且具备查看和处理权限的人员。
     *
     * @param id 报警编号
     * @param lock 是否锁定候选人记录以复核交接资格
     * @return 按用户编号排列的候选人，包含仍有资格的负责人
     */
    List<AlertDuty.Candidate> eligible(@Param("id") Long id, @Param("lock") boolean lock);

    /**
     * 合并报警创建、接单、交接和办结记录，同一秒内按操作顺序排列。
     *
     * @param id 报警编号
     * @return 按时间排列的值班事件
     */
    List<AlertDuty.Event> timeline(@Param("id") Long id);

    /**
     * 只更新版本吻合且仍在处理中的报警，更新成功后递增值班版本。
     *
     * @param duty 含原版本号的值班快照
     * @param owner 变更后的负责人编号
     * @param target 待确认的接班人编号，为空时清除待确认状态
     * @return 成功更新的报警数
     */
    int change(@Param("duty") AlertDuty duty, @Param("owner") Long owner, @Param("target") Long target);

    /**
     * 保存交接或超时跟进事件，供值班时间线追溯。
     *
     * @param id 报警编号
     * @param action 事件类型
     * @param actor 操作人编号，系统跟进时为空
     * @param from 变更前的负责人编号
     * @param to 交接目标人员编号
     * @param reason 交班说明或转派原因
     */
    void append(@Param("id") Long id, @Param("action") String action, @Param("actor") Long actor,
                @Param("from") Long from, @Param("to") Long to, @Param("reason") String reason);

    /**
     * 首次接单时以接单时间为起点设置处理时限。
     *
     * @param id 报警编号
     * @param minutes 接单后允许的处理分钟数
     */
    void start(@Param("id") Long id, @Param("minutes") int minutes);

    /**
     * 查询已到处理时限、尚未跟进且仍有合格接收人的报警。
     *
     * @param now 本轮检查时刻
     * @return 按到期时间排列的报警编号，最多一百条
     */
    List<Long> due(@Param("now") LocalDateTime now);

    /**
     * 在跟进前复核到期条件并锁定报警，避免与交接或办结冲突。
     *
     * @param id 报警编号
     * @param now 判断是否到期的时刻
     * @return 仍需跟进的负责人和版本信息，不再符合条件时为空
     */
    AlertDuty lockDue(@Param("id") Long id, @Param("now") LocalDateTime now);

    /**
     * 记录处理超时的首次跟进时间，保留负责人和原到期时间。
     *
     * @param id 报警编号
     * @param now 本轮跟进时刻
     * @return 实际标记的报警数
     */
    int markFollowed(@Param("id") Long id, @Param("now") LocalDateTime now);

    /**
     * 取消旧交班邀请，负责人变更时一并清理原负责人失效的转派和跟进提醒。
     *
     * @param id 报警编号
     * @param previousOwner 原负责人编号，归属未变时为空
     */
    void cancelTransfer(@Param("id") Long id, @Param("previousOwner") Long previousOwner);

    /**
     * 为指定收件人创建与当前值班版本关联的提醒。
     *
     * @param id 报警编号
     * @param user 接收提醒的用户编号
     * @param kind 交班、转派或跟进通知类型
     * @param version 提醒对应的值班版本号
     */
    void enqueue(@Param("id") Long id, @Param("user") Long user, @Param("kind") int kind,
                 @Param("version") long version);
}
