package com.zzyl.nursing.domain;

import java.math.BigDecimal;
import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.Digits;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Positive;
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
 * 护理等级对象 nursing_level
 *
 * @author zzyl
 * @date 2026-12-22
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ApiModel("护理等级")
public class NursingLevel extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    /** 主键ID */
    @ApiModelProperty("护理等级ID")
    private Long id;

    /** 等级名称 */
    @ApiModelProperty("护理等级名称")
    @Excel(name = "等级名称")
    @Xss
    @NotBlank(message = "名称不能为空")
    @Size(max = 50, message = "名称过长")
    private String name;

    /** 护理计划ID */
    @ApiModelProperty("护理计划ID")
    @NotNull(message = "请选择护理计划")
    @Positive(message = "护理计划编号无效")
    private Long planId;

    @ApiModelProperty("护理计划名称")
    @Excel(name = "护理计划")
    @TableField(exist = false)
    private String planName;

    /** 护理费用 */
    @ApiModelProperty("每月护理费（元）")
    @Excel(name = "护理费用")
    @NotNull(message = "请填写护理费用")
    @DecimalMin(value = "0", message = "护理费用不能为负数")
    @Digits(integer = 8, fraction = 2, message = "护理费用最多8位整数和2位小数")
    private BigDecimal fee;

    /** 状态 */
    @ApiModelProperty("状态（0禁用，1启用）")
    @Excel(name = "状态", readConverterExp = "0=禁用,1=启用")
    @NotNull(message = "请选择状态")
    @Min(value = 0, message = "状态只能为0或1")
    @Max(value = 1, message = "状态只能为0或1")
    private Integer status;

    /** 等级说明 */
    @ApiModelProperty("护理等级说明")
    @Excel(name = "等级说明")
    @Xss
    @Size(max = 255, message = "等级说明不能超过255个字符")
    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private String description;

    public void setName(String name)
    {
        this.name = name == null ? null : name.trim();
    }

    @Override
    @Xss
    @Size(max = 255, message = "备注不能超过255个字符")
    public String getRemark()
    {
        return super.getRemark();
    }
}
