package com.zzyl.nursing.insights.brief.mapper;

import com.zzyl.nursing.insights.brief.BriefWindow;
import java.time.LocalDateTime;
import java.util.List;
import lombok.Data;
import org.apache.ibatis.annotations.Param;

/**
 * 按本次入住、员工分工和统计时段查询护理摘要及其依据。
 *
 * @author zzyl
 */
public interface CareBriefMapper
{
    @Data
    class Counts
    {
        private long done;
        private long abnormal;
        private long late;
        private long waiting;
        private long overdue;
        private long unassigned;
        private long transferring;
        private long carried;
        private long upcoming;
    }

    @Data
    class Resident
    {
        private Long checkInId;
        private String elderName;
        private String bedNumber;
    }

    @Data
    class Evidence
    {
        private Long id;
        private String elderName;
        private String bedNumber;
        private String projectName;
        private LocalDateTime scheduledAt;
        private LocalDateTime dueAt;
        private LocalDateTime executedAt;
        private int status;
        private boolean overdue;
        private boolean transferring;
        private boolean unassigned;
        private boolean late;
    }

    /**
     * 列出统计时段内有可见护理任务的在住长者，供切换统计周期时选择。
     *
     * @param window 筛选可选长者的时段，不限定单次入住编号
     * @param user 当前员工编号
     * @param manager 是否可查看全员任务
     * @return 按床号和入住编号排序的长者列表
     */
    List<Resident> residents(@Param("window") BriefWindow window, @Param("user") Long user, @Param("manager") boolean manager);

    /**
     * 汇总可见任务的执行和异常情况，交班时同时统计未完成事项。
     *
     * @param window 汇总时段、交班标记和可选的入住编号
     * @param user 当前员工编号
     * @param manager 是否可查看全员任务
     * @return 全部匹配任务的统计值，不受复核明细条数限制
     */
    Counts counts(@Param("window") BriefWindow window, @Param("user") Long user, @Param("manager") boolean manager);

    /**
     * 按汇总所用的范围选取护理任务，供核对摘要中的数字和状态。
     *
     * @param window 复核时段、交班标记和可选的入住编号
     * @param user 当前员工编号
     * @param manager 是否可查看全员任务
     * @return 最多三十条任务明细，超时待办和异常记录优先
     */
    List<Evidence> sources(@Param("window") BriefWindow window, @Param("user") Long user, @Param("manager") boolean manager);
}
