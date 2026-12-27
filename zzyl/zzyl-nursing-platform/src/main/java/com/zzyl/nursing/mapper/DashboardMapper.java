package com.zzyl.nursing.mapper;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 管理首页的楼层资源、入住趋势和护理配置统计。
 *
 * @author zzyl
 */
public interface DashboardMapper
{
    /**
     * 按楼层统计房间和床位，空闲床位仅在房型启用时计为可用。
     *
     * @return 按楼层编码排列的房间数、床位数、占用数和可用数
     */
    List<Map<String, Object>> floors();

    /**
     * 按办理日期汇总新增入住记录。
     *
     * @param since 统计起始日期，包含当天
     * @return 按日期升序排列的每日办理量
     */
    List<Map<String, Object>> admissions(LocalDate since);

    /**
     * 按办理时留存的护理等级名称汇总未退住记录。
     *
     * @return 按入住数量降序排列的等级分布
     */
    List<Map<String, Object>> levels();

    /**
     * 统计当前启用的护理项目。
     *
     * @return 启用的护理项目数
     */
    int activeProjects();

    /**
     * 统计当前启用的护理计划。
     *
     * @return 启用的护理计划数
     */
    int activePlans();

    /**
     * 统计当前启用的护理等级。
     *
     * @return 启用的护理等级数
     */
    int activeLevels();
}
