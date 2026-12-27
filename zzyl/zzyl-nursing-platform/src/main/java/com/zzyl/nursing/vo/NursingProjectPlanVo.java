package com.zzyl.nursing.vo;

import com.zzyl.nursing.domain.NursingProjectPlan;
import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;

/**
 * 展示护理计划中的项目及执行安排，项目编号和周期按字符串返回。
 *
 * @author zzyl
 */
@ApiModel("护理项目执行明细")
public class NursingProjectPlanVo
{
    @ApiModelProperty("护理计划项目明细ID")
    public final Long id;
    @ApiModelProperty("护理计划ID")
    public final Long planId;
    @ApiModelProperty("护理项目ID（字符串）")
    public final String projectId;
    @ApiModelProperty("护理项目名称")
    public final String projectName;
    @ApiModelProperty("计划执行时间")
    public final String executeTime;
    @ApiModelProperty("执行周期（0按天，1按周，2按月）")
    public final String executeCycle;
    @ApiModelProperty("每个周期的执行次数")
    public final Integer executeFrequency;
    @ApiModelProperty("备注")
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
