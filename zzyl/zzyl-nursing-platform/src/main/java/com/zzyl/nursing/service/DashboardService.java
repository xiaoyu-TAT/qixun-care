package com.zzyl.nursing.service;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.zzyl.common.utils.SecurityUtils;
import com.zzyl.nursing.mapper.DashboardMapper;

/**
 * 只聚合当前角色可查看的数据，工作台不加载老人明细。
 *
 * @author zzyl
 */
@Service
public class DashboardService
{
    private static final String FLOOR_LIST_PERMISSION = "elder:floor:list";
    private static final String CHECK_IN_LIST_PERMISSION = "nursing:checkIn:list";
    private static final String PROJECT_LIST_PERMISSION = "nursing:project:list";
    private static final String PLAN_LIST_PERMISSION = "nursing:plan:list";
    private static final String LEVEL_LIST_PERMISSION = "nursing:level:list";

    private final DashboardMapper mapper;

    public DashboardService(DashboardMapper mapper)
    {
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> overview(Set<String> permissions)
    {
        LocalDate today = LocalDate.now();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("today", today);
        if (SecurityUtils.hasPermi(permissions, FLOOR_LIST_PERMISSION))
        {
            data.put("floors", mapper.floors());
        }
        if (SecurityUtils.hasPermi(permissions, CHECK_IN_LIST_PERMISSION))
        {
            data.put("admissions", mapper.admissions(today.minusDays(29)));
            data.put("levels", mapper.levels());
        }
        if (SecurityUtils.hasPermi(permissions, PROJECT_LIST_PERMISSION))
        {
            data.put("projects", mapper.activeProjects());
        }
        if (SecurityUtils.hasPermi(permissions, PLAN_LIST_PERMISSION))
        {
            data.put("plans", mapper.activePlans());
        }
        if (SecurityUtils.hasPermi(permissions, LEVEL_LIST_PERMISSION))
        {
            data.put("nursingLevels", mapper.activeLevels());
        }
        return data;
    }
}
