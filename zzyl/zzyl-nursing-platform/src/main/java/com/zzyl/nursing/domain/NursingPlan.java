package com.zzyl.nursing.domain;

import java.util.List;
import javax.validation.Valid;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import com.zzyl.common.xss.Xss;
import org.apache.commons.lang3.builder.ToStringBuilder;
import org.apache.commons.lang3.builder.ToStringStyle;
import com.zzyl.common.annotation.Excel;
import com.zzyl.common.core.domain.BaseEntity;

/**
 * 护理计划对象 nursing_plan
 *
 * @author zzyl
 * @date 2026-12-22
 */
public class NursingPlan extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    /** 编号 */
    private Long id;

    /** 新增等级时屏蔽已被占用的计划，编辑时允许保留当前关联。 */
    private Long levelId;

    public Long getLevelId() { return levelId; }
    public void setLevelId(Long levelId) { this.levelId = levelId; }

    /** 排序号 */
    @Excel(name = "排序号")
    @Min(value = 0, message = "排序号不能为负数")
    private Integer sortNo;

    /** 名称 */
    @Excel(name = "名称")
    @Xss
    @NotBlank(message = "计划名称不能为空")
    @Size(max = 255, message = "计划名称不能超过255个字符")
    private String planName;

    /** 状态 */
    @Excel(name = "状态", readConverterExp = "0=禁用,1=启用")
    @NotNull(message = "请选择状态")
    @Min(value = 0, message = "状态只能为0或1")
    @Max(value = 1, message = "状态只能为0或1")
    private Integer status;

    /** 护理计划和项目关联信息 */
    @Valid
    private List<@NotNull(message = "护理项目不能为空") NursingProjectPlan> nursingProjectPlanList;

    public void setId(Long id)
    {
        this.id = id;
    }

    public Long getId()
    {
        return id;
    }

    public void setSortNo(Integer sortNo)
    {
        this.sortNo = sortNo;
    }

    public Integer getSortNo()
    {
        return sortNo;
    }

    public void setPlanName(String planName)
    {
        this.planName = planName == null ? null : planName.trim();
    }

    public String getPlanName()
    {
        return planName;
    }

    public void setStatus(Integer status)
    {
        this.status = status;
    }

    public Integer getStatus()
    {
        return status;
    }

    public List<NursingProjectPlan> getNursingProjectPlanList()
    {
        return nursingProjectPlanList;
    }

    public void setNursingProjectPlanList(List<NursingProjectPlan> nursingProjectPlanList)
    {
        this.nursingProjectPlanList = nursingProjectPlanList;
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
            .append("sortNo", getSortNo())
            .append("planName", getPlanName())
            .append("status", getStatus())
            .append("createTime", getCreateTime())
            .append("updateTime", getUpdateTime())
            .append("createBy", getCreateBy())
            .append("updateBy", getUpdateBy())
            .append("remark", getRemark())
            .append("nursingProjectPlanList", getNursingProjectPlanList())
            .toString();
    }
}
