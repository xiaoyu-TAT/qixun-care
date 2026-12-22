package com.zzyl.nursing.dto;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;

/** 家属关系依次为子女、配偶、亲属、朋友、社工和其他。 */
public class ElderFamilyDto
{
    @NotBlank(message = "请填写家属姓名")
    @Size(max = 50, message = "家属姓名过长")
    private String name;

    @NotBlank(message = "请填写家属电话")
    @Pattern(regexp = "[+]?[0-9][0-9 -]{5,18}", message = "家属电话格式不正确")
    private String phone;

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
