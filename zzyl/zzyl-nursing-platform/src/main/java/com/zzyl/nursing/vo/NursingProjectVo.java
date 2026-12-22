package com.zzyl.nursing.vo;

/** 选择器中使用字符串 ID，与计划明细回显保持一致。 */
public class NursingProjectVo
{
    private String label;
    private String value;
    private Integer status;

    public String getLabel() { return label; }
    public void setLabel(String label) { this.label = label; }

    public String getValue() { return value; }
    public void setValue(String value) { this.value = value; }

    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }
}
