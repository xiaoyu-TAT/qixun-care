package com.zzyl.nursing.domain;

import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;

/**
 * 关联选择器只返回编号、名称、状态和计划已绑定的等级编号。
 *
 * @author zzyl
 */
@ApiModel("护理项目或计划选项")
public class NursingOption
{
    @ApiModelProperty("护理项目或计划ID")
    private Long id;
    @ApiModelProperty("护理项目或计划名称")
    private String name;
    @ApiModelProperty("状态（0禁用，1启用）")
    private Integer status;
    @ApiModelProperty("计划已关联的护理等级ID")
    private Long levelId;

    public Long getId()
    {
        return id;
    }

    public void setId(Long id)
    {
        this.id = id;
    }

    public String getName()
    {
        return name;
    }

    public void setName(String name)
    {
        this.name = name;
    }

    public Integer getStatus()
    {
        return status;
    }

    public void setStatus(Integer status)
    {
        this.status = status;
    }

    public Long getLevelId()
    {
        return levelId;
    }

    public void setLevelId(Long levelId)
    {
        this.levelId = levelId;
    }
}
