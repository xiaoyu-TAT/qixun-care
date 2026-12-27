package com.zzyl.nursing.iot.mapper;

import com.zzyl.nursing.iot.AlertResponseDay;
import com.zzyl.nursing.iot.AlertNotice;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Param;

/**
 * 管理接单时限、超时升级提醒和按日汇总的响应数据。
 *
 * @author zzyl
 */
public interface AlertResponseMapper
{
    /**
     * 从报警创建时间起算接单时限，避免迟到的设备读数缩短响应时间。
     *
     * @param id 报警编号
     * @param minutes 允许等待接单的分钟数
     */
    void start(@Param("id") Long id, @Param("minutes") int minutes);

    /**
     * 查找已超时且尚未接单或升级的报警，要求原收件人中有在用管理员。
     *
     * @param now 检查接单时限的时刻
     * @return 按接单期限排列的报警编号，最多一百条
     */
    List<Long> due(@Param("now") LocalDateTime now);

    /**
     * 与接单操作竞争同一报警，锁定后复核升级条件。
     *
     * @param id 报警编号
     * @param now 判断是否超时的时刻
     * @return 管理员升级提醒所需的信息，已不满足条件时为空
     */
    AlertNotice lockDue(@Param("id") Long id, @Param("now") LocalDateTime now);

    /**
     * 仅在尚未升级时记录首次升级时刻。
     *
     * @param id 报警编号
     * @param now 本次升级时刻
     * @return 实际登记升级的记录数
     */
    int markEscalated(@Param("id") Long id, @Param("now") LocalDateTime now);

    /**
     * 升级前取消同一收件人尚未确认的新报警提醒。
     *
     * @param id 报警编号
     * @param user 接收升级提醒的管理员编号
     */
    void replacePending(@Param("id") Long id, @Param("user") Long user);

    /**
     * 为超时未接单的报警写入升级提醒。
     *
     * @param notice 含报警编号、管理员编号和通知类型的提醒
     * @param next 首次重试时刻
     */
    void enqueue(@Param("notice") AlertNotice notice, @Param("next") LocalDateTime next);

    /**
     * 按报警创建日期汇总收件人的响应情况，分别统计各阶段的有效耗时及样本数。
     *
     * @param user 收件人编号
     * @param since 统计首日的起始时刻
     * @param now 统计截止时刻，也用于判定未接单报警是否超时
     * @return 按日期升序排列的每日统计结果
     */
    List<AlertResponseDay> daily(@Param("user") Long user, @Param("since") LocalDateTime since,
                                 @Param("now") LocalDateTime now);
}
