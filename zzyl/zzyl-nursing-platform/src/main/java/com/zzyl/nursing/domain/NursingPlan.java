package com.zzyl.nursing.domain;

import java.util.List;
import javax.validation.Valid;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import com.zzyl.common.xss.Xss;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import com.zzyl.common.annotation.Excel;
import com.zzyl.common.core.domain.BaseEntity;
import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;

/**
 * 护理计划对象 nursing_plan
 *
 * @author zzyl
 * @date 2026-12-22
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ApiModel("护理计划")
public class NursingPlan extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    /** 编号 */
    @ApiModelProperty("护理计划ID")
    private Long id;

    /** 新增等级时屏蔽已被占用的计划，编辑时允许保留当前关联。 */
    @ApiModelProperty("计划已关联的护理等级ID")
    @TableField(exist = false)
    private Long levelId;

    /** 排序号 */
    @ApiModelProperty("排序号")
    @Excel(name = "排序号")
    @Min(value = 0, message = "排序号不能为负数")
    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private Integer sortNo;

    /** 名称 */
    @ApiModelProperty("护理计划名称")
    @Excel(name = "名称")
    @Xss
    @NotBlank(message = "计划名称不能为空")
    @Size(max = 255, message = "计划名称不能超过255个字符")
    private String planName;

    /** 状态 */
    @ApiModelProperty("状态（0禁用，1启用）")
    @Excel(name = "状态", readConverterExp = "0=禁用,1=启用")
    @NotNull(message = "请选择状态")
    @Min(value = 0, message = "状态只能为0或1")
    @Max(value = 1, message = "状态只能为0或1")
    private Integer status;

    /** 护理计划和项目关联信息 */
    @ApiModelProperty("护理计划中的项目执行明细")
    @Valid
    @TableField(exist = false)
    private List<@NotNull(message = "护理项目不能为空") NursingProjectPlan> nursingProjectPlanList;

    public void setPlanName(String planName)
    {
        this.planName = planName == null ? null : planName.trim();
    }

    @Override
    @Xss
    @Size(max = 255, message = "备注不能超过255个字符")
    public String getRemark()
    {
        return super.getRemark();
    }
}
