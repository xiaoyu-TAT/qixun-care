package com.zzyl.nursing.domain;

import javax.validation.constraints.NotNull;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import javax.validation.constraints.Min;
import javax.validation.constraints.Max;
import com.zzyl.common.core.domain.BaseEntity;
import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;

/**
 * 楼层信息，按排序号和 ID 排列。
 *
 * @author zzyl
 */
@ApiModel("楼层")
public class Floor extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    @ApiModelProperty("楼层ID")
    private Long id;

    @ApiModelProperty("楼层名称")
    @NotBlank(message = "楼层名称不能为空")
    @Size(max = 50, message = "楼层名称最多50个字")
    private String name;

    @ApiModelProperty("楼层排序号")
    @NotNull(message = "请填写排序号")
    @Min(0)
    @Max(99999999)
    private Integer code;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public Integer getCode() { return code; }
    public void setCode(Integer code) { this.code = code; }
}
