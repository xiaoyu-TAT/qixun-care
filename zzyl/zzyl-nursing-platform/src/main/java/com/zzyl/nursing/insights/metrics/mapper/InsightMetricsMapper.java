package com.zzyl.nursing.insights.metrics.mapper;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.zzyl.nursing.insights.metrics.MetricWindow;
import com.zzyl.nursing.insights.metrics.OperationsMetrics.Beds;
import com.zzyl.nursing.insights.metrics.OperationsMetrics.Day;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import org.apache.ibatis.annotations.Param;

/**
 * 查询有权查看的长者健康读数及全院分日运营数据。
 *
 * @author zzyl
 */
public interface InsightMetricsMapper
{
    @Getter
    @Setter
    class Resident
    {
        private Long checkInId;
        private String elderName;
        private String bedNumber;
        @JsonIgnore private Long elderId;
        @JsonIgnore private Long deviceId;
        @JsonIgnore private Integer bindingVersion;
        @JsonIgnore private LocalDateTime since;
    }

    @Getter
    @Setter
    class Reading
    {
        private LocalDate day;
        private String indicator;
        private long samples;
        private BigDecimal total;
    }

    /**
     * 按当班分工和未完成任务筛选在住长者，查询单次入住时同时读取手表绑定信息。
     *
     * @param user 当前员工编号
     * @param manager 是否可查看全部在住长者
     * @param id 入住编号，传入 {@code null} 时查询可选长者列表
     * @param now 核验入住和合同有效性的时刻
     * @param shift 当前班次序号，从零开始
     * @return 按床号和入住编号排序的可见长者
     */
    List<Resident> residents(@Param("user") Long user, @Param("manager") boolean manager,
                             @Param("id") Long id, @Param("now") LocalDateTime now, @Param("shift") int shift);

    /**
     * 按日期和指标汇总当前长者、本次手表绑定下的有效数值。
     *
     * @param scope 已核准的长者、设备和绑定版本
     * @param start 统计周期与本次有效绑定的共同起点，含该时刻
     * @param now 统计截止时刻，含该时刻
     * @return 各指标每日的样本数和读数总和，未采样的日期不生成记录
     */
    List<Reading> readings(@Param("scope") Resident scope, @Param("start") LocalDateTime start,
                           @Param("now") LocalDateTime now);

    /**
     * 统计查询时全院床位的占用情况。
     *
     * @return 床位总数及占用数
     */
    Beds beds();

    /**
     * 以入住开始时间和记录创建时间中较晚者确定入住日期。
     *
     * @param window 入住统计时段
     * @return 各日新增入住记录数
     */
    List<Day> admissions(MetricWindow window);

    /**
     * 按计划日期汇总已到执行时间且未作废的护理任务。
     *
     * @param window 计划时间范围，截止时刻同时限定有效执行时间
     * @return 每日应执行、正常完成和异常执行的任务数
     */
    List<Day> tasks(MetricWindow window);

    /**
     * 按创建日期汇总报警，仅计入从报警发生到统计截止时刻之间的接单。
     *
     * @param window 报警创建时段及有效接单的截止时刻
     * @return 每日报警数、有效接单数和接单耗时总秒数
     */
    List<Day> alerts(MetricWindow window);

    /**
     * 按预约到访日期统计探访情况，区分已完成、已取消和过期未到访。
     *
     * @param window 到访时间范围，截止时刻用于判定预约是否过期
     * @return 每日探访预约总数和各状态数量
     */
    List<Day> visits(MetricWindow window);

    /**
     * 按创建日期汇总护理订单，金额排除已取消和已停止的服务。
     *
     * @param window 订单创建时段
     * @return 每日订单总数、各状态数量和有效订单金额
     */
    List<Day> orders(MetricWindow window);

    /**
     * 按出账日期汇总账单，仅将出账后至统计截止时刻内的确认计入已确认金额。
     *
     * @param window 账单创建时段及有效确认的截止时刻
     * @return 每日出账与已确认的账单数和金额
     */
    List<Day> bills(MetricWindow window);
}
