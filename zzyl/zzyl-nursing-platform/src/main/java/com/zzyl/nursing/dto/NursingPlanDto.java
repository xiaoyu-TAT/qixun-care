package com.zzyl.nursing.dto;

import java.util.List;
import javax.validation.Valid;
import javax.validation.constraints.AssertTrue;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import javax.validation.groups.Default;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.zzyl.common.xss.Xss;
import com.zzyl.nursing.domain.NursingPlan;
import com.zzyl.nursing.domain.NursingProjectPlan;
import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;

/**
 * 只接收可编辑字段，操作人由登录上下文提供。
 *
 * @author zzyl
 */
@ApiModel("护理计划表单")
public class NursingPlanDto
{
    public interface Add extends Default {}

    @ApiModelProperty("护理计划ID，修改时必填")
    private Long id;

    @ApiModelProperty("排序号")
    @Min(value = 0, message = "排序号不能为负数")
    private Integer sortNo;

    @ApiModelProperty("护理计划名称")
    @Xss
    @NotBlank(groups = Add.class, message = "计划名称不能为空")
    @Size(max = 255, message = "计划名称不能超过255个字符")
    private String planName;

    @ApiModelProperty("状态（0禁用，1启用）")
    @NotNull(message = "请选择状态")
    @Min(value = 0, message = "状态只能为0或1")
    @Max(value = 1, message = "状态只能为0或1")
    private Integer status;

    @ApiModelProperty("备注")
    @Xss
    @Size(max = 255, message = "备注不能超过255个字符")
    private String remark;

    @ApiModelProperty("护理计划中的项目执行明细")
    @Valid
    private List<@NotNull(message = "护理项目不能为空") NursingProjectPlan> projectPlans;

    @JsonIgnore
    @AssertTrue(message = "请填写计划名称。")
    public boolean isNameOrStatusOnly()
    {
        return planName == null ? id != null && projectPlans == null && sortNo == null && remark == null
            : !planName.isBlank();
    }

    @ApiModelProperty("兼容旧版表单的项目执行明细列表")
    @JsonSetter("nursingProjectPlanList")
    public void setLegacyItems(List<NursingProjectPlan> items)
    {
        if (projectPlans == null)
        {
            projectPlans = items;
        }
    }

    public NursingPlan toPlan()
    {
        NursingPlan plan = new NursingPlan();
        plan.setId(id);
        plan.setPlanName(planName);
        plan.setSortNo(sortNo);
        plan.setStatus(status);
        plan.setRemark(remark);
        plan.setNursingProjectPlanList(projectPlans);
        return plan;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Integer getSortNo() { return sortNo; }
    public void setSortNo(Integer sortNo) { this.sortNo = sortNo; }

    public String getPlanName() { return planName; }
    public void setPlanName(String planName) { this.planName = planName; }

    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }

    public String getRemark() { return remark; }
    public void setRemark(String remark) { this.remark = remark; }

    public List<NursingProjectPlan> getProjectPlans() { return projectPlans; }
    public void setProjectPlans(List<NursingProjectPlan> projectPlans) { this.projectPlans = projectPlans; }
}
