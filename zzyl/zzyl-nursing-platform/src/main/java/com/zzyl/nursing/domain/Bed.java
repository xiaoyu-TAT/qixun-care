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
 * 床位状态由入住业务维护。
 *
 * @author zzyl
 */
@ApiModel("床位")
public class Bed extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    @ApiModelProperty("床位ID")
    private Long id;

    @ApiModelProperty("房间ID")
    @NotNull(message = "请选择房间")
    private Long roomId;

    @ApiModelProperty("床位编号")
    @NotBlank(message = "床位编号不能为空")
    @Size(max = 50, message = "床位编号最多50个字")
    private String bedNumber;

    @ApiModelProperty("排序号")
    @NotNull(message = "请填写排序号")
    @Min(0)
    @Max(99999999)
    private Integer sort;

    @ApiModelProperty("床位状态（0空闲，1已入住）")
    private Integer bedStatus;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getRoomId() { return roomId; }
    public void setRoomId(Long roomId) { this.roomId = roomId; }

    public String getBedNumber() { return bedNumber; }
    public void setBedNumber(String bedNumber) { this.bedNumber = bedNumber; }

    public Integer getSort() { return sort; }
    public void setSort(Integer sort) { this.sort = sort; }

    public Integer getBedStatus() { return bedStatus; }
    public void setBedStatus(Integer bedStatus) { this.bedStatus = bedStatus; }
}
