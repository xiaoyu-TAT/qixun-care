package com.zzyl.nursing.domain;

import java.math.BigDecimal;
import com.zzyl.common.utils.file.AttachmentPaths;
import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.Digits;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Pattern;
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
 * 护理项目对象 nursing_project
 *
 * @author zzyl
 * @date 2026-12-22
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ApiModel("护理项目")
public class NursingProject extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    /** 编号 */
    @ApiModelProperty("护理项目ID")
    private Long id;

    /** 名称 */
    @ApiModelProperty("护理项目名称")
    @Excel(name = "名称")
    @Xss
    @NotBlank(message = "名称不能为空")
    @Size(max = 100, message = "名称过长")
    private String name;

    /** 排序号 */
    @ApiModelProperty("排序号")
    @Excel(name = "排序号")
    @Min(value = 0, message = "排序号不能为负数")
    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private Integer orderNo;

    /** 单位 */
    @ApiModelProperty("护理项目计价单位")
    @Excel(name = "单位")
    @Xss
    @Size(max = 50, message = "单位不能超过50个字符")
    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private String unit;

    /** 价格 */
    @ApiModelProperty("护理项目单价（元）")
    @Excel(name = "价格")
    @DecimalMin(value = "0", message = "价格不能为负数")
    @Digits(integer = 8, fraction = 2, message = "价格最多8位整数和2位小数")
    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private BigDecimal price;

    /** 图片 */
    @ApiModelProperty("已上传的护理项目图片路径")
    @Excel(name = "图片")
    @Size(max = 255, message = "图片路径过长")
    @Pattern(regexp = "^$|" + AttachmentPaths.LEGACY_IMAGE + "|" + AttachmentPaths.PROJECT,
            message = "请选择已上传的项目图片")
    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private String image;

    /** 护理要求 */
    @ApiModelProperty("护理要求")
    @Excel(name = "护理要求")
    @Xss
    @Size(max = 255, message = "护理要求不能超过255个字符")
    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private String nursingRequirement;

    /** 状态 */
    @ApiModelProperty("状态（0禁用，1启用）")
    @Excel(name = "状态", readConverterExp = "0=禁用,1=启用")
    @NotNull(message = "请选择状态")
    @Min(value = 0, message = "状态只能为0或1")
    @Max(value = 1, message = "状态只能为0或1")
    private Integer status;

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
