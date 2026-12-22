package com.zzyl.nursing.vo;

import java.util.List;
import com.fasterxml.jackson.annotation.JsonInclude;

/** 级联选择器的一层，叶子节点省略 children。 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public class TreeVo
{
    private String value;
    private String label;
    private List<TreeVo> children;

    public String getValue() { return value; }
    public void setValue(String value) { this.value = value; }

    public String getLabel() { return label; }
    public void setLabel(String label) { this.label = label; }

    public List<TreeVo> getChildren() { return children; }
    public void setChildren(List<TreeVo> children) { this.children = children; }
}
