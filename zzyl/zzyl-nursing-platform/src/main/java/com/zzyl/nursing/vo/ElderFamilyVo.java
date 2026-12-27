package com.zzyl.nursing.vo;

import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;

/**
 * 本次入住登记的家属。
 *
 * @author zzyl
 */
@ApiModel("入住家属详情")
public class ElderFamilyVo
{
    @ApiModelProperty("家属姓名")
    private String name;
    @ApiModelProperty("家属联系电话")
    private String phone;
    @ApiModelProperty("与老人的关系（0子女，1配偶，2亲属，3朋友，4社工，5其他）")
    private String kinship;

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }

    public String getKinship() { return kinship; }
    public void setKinship(String kinship) { this.kinship = kinship; }
}
