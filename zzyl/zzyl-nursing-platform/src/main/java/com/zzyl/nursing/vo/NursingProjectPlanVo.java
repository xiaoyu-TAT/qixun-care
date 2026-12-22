package com.zzyl.nursing.vo;

import com.zzyl.nursing.domain.NursingProjectPlan;

public class NursingProjectPlanVo
{
    public final Long id;
    public final Long planId;
    public final String projectId;
    public final String projectName;
    public final String executeTime;
    public final String executeCycle;
    public final Integer executeFrequency;
    public final String remark;

    public NursingProjectPlanVo(NursingProjectPlan row)
    {
        id = row.getId();
        planId = row.getPlanId();
        projectId = row.getProjectId().toString();
        projectName = row.getProjectName();
        executeTime = row.getExecuteTime();
        executeCycle = row.getExecuteCycle().toString();
        executeFrequency = row.getExecuteFrequency();
        remark = row.getRemark();
    }
}
