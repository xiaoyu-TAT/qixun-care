package com.zzyl.nursing.dto;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;
import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;

/**
 * 家属关系依次为子女、配偶、亲属、朋友、社工和其他。
 *
 * @author zzyl
 */
@ApiModel("家属登记信息")
public class ElderFamilyDto
{
    @ApiModelProperty("家属姓名")
    @NotBlank(message = "请填写家属姓名")
    @Size(max = 50, message = "家属姓名过长")
    private String name;

    @ApiModelProperty("家属联系电话")
    @NotBlank(message = "请填写家属电话")
    @Pattern(regexp = "[+]?[0-9][0-9 -]{5,18}", message = "家属电话格式不正确")
    private String phone;

    @ApiModelProperty("与老人的关系（0子女，1配偶，2亲属，3朋友，4社工，5其他）")
    @NotBlank(message = "请选择与老人的关系")
    @Pattern(regexp = "[0-5]", message = "家属关系无效")
    private String kinship;

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }

    public String getKinship() { return kinship; }
    public void setKinship(String kinship) { this.kinship = kinship; }
}
