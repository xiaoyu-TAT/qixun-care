package com.zzyl.nursing.domain;

import java.math.BigDecimal;
import javax.validation.constraints.Digits;
import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.Pattern;
import com.zzyl.common.utils.file.AttachmentPaths;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import javax.validation.constraints.Min;
import javax.validation.constraints.Max;
import com.zzyl.common.core.domain.BaseEntity;
import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;

/**
 * 房型定价与房间容量。
 *
 * @author zzyl
 */
@ApiModel("房型")
public class RoomType extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    @ApiModelProperty("房型ID")
    private Long id;

    @ApiModelProperty("房型名称")
    @NotBlank(message = "房型名称不能为空")
    @Size(max = 50, message = "房型名称最多50个字")
    private String name;

    @ApiModelProperty("每间房可设置的床位数")
    @NotNull(message = "请填写床位数")
    @Min(1)
    @Max(100)
    private Integer bedCount;

    @ApiModelProperty("每月床位费（元）")
    @NotNull(message = "请填写床位费")
    @Digits(integer = 8, fraction = 2)
    @DecimalMin("0")
    private BigDecimal price;

    @ApiModelProperty("房型介绍")
    @Size(max = 500, message = "房型介绍最多500个字")
    private String introduction;

    @ApiModelProperty("房型图片路径")
    @Pattern(regexp = "^$|" + AttachmentPaths.ROOM, message = "请选择上传后的房型图片")
    private String photo;

    @ApiModelProperty("状态（0禁用，1启用）")
    @NotNull(message = "请选择状态")
    @Min(0)
    @Max(1)
    private Integer status;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public Integer getBedCount() { return bedCount; }
    public void setBedCount(Integer bedCount) { this.bedCount = bedCount; }

    public BigDecimal getPrice() { return price; }
    public void setPrice(BigDecimal price) { this.price = price; }

    public String getIntroduction() { return introduction; }
    public void setIntroduction(String introduction) { this.introduction = introduction; }

    public String getPhoto() { return photo; }
    public void setPhoto(String photo) { this.photo = photo; }

    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }
}
