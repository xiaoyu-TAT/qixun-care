package com.zzyl.nursing.domain;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Positive;
import javax.validation.constraints.Size;
import com.zzyl.common.xss.Xss;
import org.apache.commons.lang3.builder.ToStringBuilder;
import org.apache.commons.lang3.builder.ToStringStyle;
import com.zzyl.common.annotation.Excel;
import com.zzyl.common.core.domain.BaseEntity;
import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;

/**
 * 护理计划和项目关联对象 nursing_project_plan
 *
 * @author zzyl
 * @date 2026-12-22
 */
@ApiModel("护理计划项目明细")
public class NursingProjectPlan extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    /** 编号 */
    @ApiModelProperty("护理计划项目明细ID")
    private Long id;

    /** 计划编号 */
    @ApiModelProperty("护理计划ID")
    @Excel(name = "计划编号")
    private Long planId;

    /** 项目编号 */
    @ApiModelProperty("护理项目ID")
    @Excel(name = "项目编号")
    @NotNull(message = "请选择护理项目")
    @Positive(message = "护理项目编号无效")
    private Long projectId;

    /** 项目名称仅用于查看，写入明细时只保存项目 ID。 */
    @ApiModelProperty("护理项目名称")
    private String projectName;

    public String getProjectName() { return projectName; }
    public void setProjectName(String projectName) { this.projectName = projectName; }

    /** 计划执行时间 */
    @ApiModelProperty("计划执行时间")
    @Excel(name = "计划执行时间")
    @NotBlank(message = "请填写执行时间")
    @Size(max = 50, message = "执行时间不能超过50个字符")
    @Xss
    private String executeTime;

    /** 执行周期（0：天，1：周，2：月） */
    @ApiModelProperty("执行周期（0按天，1按周，2按月）")
    @Excel(name = "执行周期", readConverterExp = "0=天,1=周,2=月")
    @NotNull(message = "请选择执行周期")
    @Min(value = 0, message = "执行周期无效")
    @Max(value = 2, message = "执行周期无效")
    private Integer executeCycle;

    /** 执行频次 */
    @ApiModelProperty("每个周期的执行次数")
    @Excel(name = "执行频次")
    @NotNull(message = "请填写执行频次")
    @Positive(message = "执行频次必须大于0")
    private Integer executeFrequency;

    public void setId(Long id)
    {
        this.id = id;
    }

    public Long getId()
    {
        return id;
    }

    public void setPlanId(Long planId)
    {
        this.planId = planId;
    }

    public Long getPlanId()
    {
        return planId;
    }

    public void setProjectId(Long projectId)
    {
        this.projectId = projectId;
    }

    public Long getProjectId()
    {
        return projectId;
    }

    public void setExecuteTime(String executeTime)
    {
        this.executeTime = executeTime;
    }

    public String getExecuteTime()
    {
        return executeTime;
    }

    public void setExecuteCycle(Integer executeCycle)
    {
        this.executeCycle = executeCycle;
    }

    public Integer getExecuteCycle()
    {
        return executeCycle;
    }

    public void setExecuteFrequency(Integer executeFrequency)
    {
        this.executeFrequency = executeFrequency;
    }

    public Integer getExecuteFrequency()
    {
        return executeFrequency;
    }

    @Override
    @Xss
    @Size(max = 255, message = "备注不能超过255个字符")
    public String getRemark()
    {
        return super.getRemark();
    }

    @Override
    public String toString() {
        return new ToStringBuilder(this,ToStringStyle.MULTI_LINE_STYLE)
            .append("id", getId())
            .append("planId", getPlanId())
            .append("projectId", getProjectId())
            .append("executeTime", getExecuteTime())
            .append("executeCycle", getExecuteCycle())
            .append("executeFrequency", getExecuteFrequency())
            .append("createTime", getCreateTime())
            .append("updateTime", getUpdateTime())
            .append("createBy", getCreateBy())
            .append("updateBy", getUpdateBy())
            .append("remark", getRemark())
            .toString();
    }
}
