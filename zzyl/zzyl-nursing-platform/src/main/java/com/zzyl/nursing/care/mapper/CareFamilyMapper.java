package com.zzyl.nursing.care.mapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import org.apache.ibatis.annotations.Param;

/**
 * 家属端护理反馈及手表指标查询，按本次入住限制可见范围。
 *
 * @author zzyl
 */
public interface CareFamilyMapper
{
    @Getter
    @Setter
    class Scope
    {
        private Long stayId;
        private Long elderId;
        private LocalDateTime since;
    }

    @Getter
    @Setter
    class Feedback
    {
        private String projectName;
        private LocalDateTime scheduledAt;
        private LocalDateTime executedAt;
        private int status;
    }

    /**
     * 核对会员绑定、合同联系人、在住床位及合同有效期。
     *
     * @param member 登录会员编号
     * @param link 家人绑定记录编号
     * @param now 判断入住和合同是否有效的时间
     * @return 可见的入住、长者和起始时间，无权查看时返回 {@code null}
     */
    Scope scope(@Param("member") Long member, @Param("link") Long link, @Param("now") LocalDateTime now);

    /**
     * 按实际执行时间倒序查询已完成或异常的护理任务，不含内部备注和员工信息。
     *
     * @param scope 已核验的家属查询范围
     * @param from 执行时间下限，含该时刻
     * @param until 执行时间上限，不含该时刻
     * @param now 允许展示的最晚执行时间
     * @param offset 跳过的反馈条数
     * @param size 本次最多读取的条数，含判断下一页所需的额外一条
     * @return 家属可见的护理项目、计划时间、执行时间及结果
     */
    List<Feedback> feedback(@Param("scope") Scope scope, @Param("from") LocalDateTime from,
                            @Param("until") LocalDateTime until, @Param("now") LocalDateTime now,
                            @Param("offset") int offset, @Param("size") int size);

    @Getter
    @Setter
    class Day
    {
        private LocalDate day;
        private boolean active;
        private int completed;
        private int abnormal;
        private BigDecimal heartRate;
        private BigDecimal temperature;
        private BigDecimal oxygen;
    }

    /**
     * 按实际执行日分别统计正常完成和异常的护理次数。
     *
     * @param scope 已核验的家属查询范围
     * @param from 统计开始时间，含该时刻
     * @param until 统计结束时间，不含该时刻
     * @param now 允许计入的最晚执行时间
     * @return 有执行记录的日期及当日两类任务的数量
     */
    List<Day> careTotals(@Param("scope") Scope scope, @Param("from") LocalDateTime from,
                         @Param("until") LocalDateTime until, @Param("now") LocalDateTime now);

    /**
     * 汇总当前绑定手表在本次入住期间上报的有效数值。
     *
     * @param scope 已核验的家属查询范围
     * @param from 上报时间下限，含该时刻
     * @param until 上报时间上限，不含该时刻
     * @param now 允许计入的最晚上报时间
     * @return 按日计算的心率、体温和血氧均值
     */
    List<Day> watchAverages(@Param("scope") Scope scope, @Param("from") LocalDateTime from,
                            @Param("until") LocalDateTime until, @Param("now") LocalDateTime now);
}
