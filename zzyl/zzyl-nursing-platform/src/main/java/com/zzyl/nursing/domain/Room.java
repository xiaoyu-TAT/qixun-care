package com.zzyl.nursing.domain;

import java.math.BigDecimal;
import java.util.List;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import javax.validation.constraints.Min;
import javax.validation.constraints.Max;
import com.zzyl.common.core.domain.BaseEntity;

/** 房间及其所属楼层和房型信息。 */
public class Room extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    private Long id;

    @NotNull(message = "请选择楼层")
    private Long floorId;

    @NotNull(message = "请选择房型")
    private Long roomTypeId;

    @NotBlank(message = "房间编号不能为空")
    @Size(max = 32, message = "房间编号最多32个字")
    private String code;

    @NotNull(message = "请填写排序号")
    @Min(0)
    @Max(99999999)
    private Integer sort;

    private String floorName;
    private String typeName;
    private Integer typeStatus;
    private Integer bedCount;
    private BigDecimal price;
    private List<Bed> bedVoList;

    public Long getRoomId() { return id; }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getFloorId() { return floorId; }
    public void setFloorId(Long floorId) { this.floorId = floorId; }

    public Long getRoomTypeId() { return roomTypeId; }
    public void setRoomTypeId(Long roomTypeId) { this.roomTypeId = roomTypeId; }

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }

    public Integer getSort() { return sort; }
    public void setSort(Integer sort) { this.sort = sort; }

    public String getFloorName() { return floorName; }
    public void setFloorName(String floorName) { this.floorName = floorName; }

    public String getTypeName() { return typeName; }
    public void setTypeName(String typeName) { this.typeName = typeName; }

    public Integer getTypeStatus() { return typeStatus; }
    public void setTypeStatus(Integer typeStatus) { this.typeStatus = typeStatus; }

    public Integer getBedCount() { return bedCount; }
    public void setBedCount(Integer bedCount) { this.bedCount = bedCount; }

    public BigDecimal getPrice() { return price; }
    public void setPrice(BigDecimal price) { this.price = price; }

    public List<Bed> getBedVoList() { return bedVoList; }
    public void setBedVoList(List<Bed> bedVoList) { this.bedVoList = bedVoList; }
}
