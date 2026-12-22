package com.zzyl.nursing.domain;

/** 关联选择器只返回编号、名称、状态和计划已绑定的等级编号。 */
public class NursingOption
{
    private Long id;
    private String name;
    private Integer status;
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
