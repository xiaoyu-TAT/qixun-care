package com.zzyl.nursing.vo;

import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;

/**
 * 选择器中使用字符串 ID，与计划明细回显保持一致。
 *
 * @author zzyl
 */
@ApiModel("护理项目选项")
public class NursingProjectVo
{
    @ApiModelProperty("护理项目名称")
    private String label;
    @ApiModelProperty("护理项目ID（字符串）")
    private String value;
    @ApiModelProperty("状态（0禁用，1启用）")
    private Integer status;

    public String getLabel() { return label; }
    public void setLabel(String label) { this.label = label; }

    public String getValue() { return value; }
    public void setValue(String value) { this.value = value; }

    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }
}
