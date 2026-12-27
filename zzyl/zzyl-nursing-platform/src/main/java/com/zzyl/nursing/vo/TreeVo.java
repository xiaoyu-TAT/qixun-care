package com.zzyl.nursing.vo;

import java.util.List;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;

/**
 * 级联选择器的一层，叶子节点省略 children。
 *
 * @author zzyl
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
@ApiModel("楼层房间床位树节点")
public class TreeVo
{
    @ApiModelProperty("当前楼层、房间或床位的ID")
    private String value;
    @ApiModelProperty("楼层名称、房间编号或床位编号")
    private String label;
    @ApiModelProperty("下级节点，床位节点无此字段")
    private List<TreeVo> children;

    public String getValue() { return value; }
    public void setValue(String value) { this.value = value; }

    public String getLabel() { return label; }
    public void setLabel(String label) { this.label = label; }

    public List<TreeVo> getChildren() { return children; }
    public void setChildren(List<TreeVo> children) { this.children = children; }
}
