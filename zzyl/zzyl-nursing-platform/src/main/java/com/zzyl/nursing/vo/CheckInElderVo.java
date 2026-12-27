package com.zzyl.nursing.vo;

import java.time.LocalDate;
import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;

/**
 * 已授权查看的老人基本信息。
 *
 * @author zzyl
 */
@ApiModel("入住老人详情")
public class CheckInElderVo
{
    @ApiModelProperty("老人ID")
    private Long id;
    @ApiModelProperty("老人姓名")
    private String name;
    @ApiModelProperty("老人身份证号（18位）")
    private String idCardNo;
    @ApiModelProperty("出生日期（yyyy-MM-dd）")
    private LocalDate birthday;
    @ApiModelProperty("性别（0女，1男）")
    private Integer sex;
    @ApiModelProperty("老人联系电话")
    private String phone;
    @ApiModelProperty("家庭住址")
    private String address;
    @ApiModelProperty("老人照片路径")
    private String image;
    @ApiModelProperty("身份证人像面图片路径")
    private String idCardPortraitImg;
    @ApiModelProperty("身份证国徽面图片路径")
    private String idCardNationalEmblemImg;
    @ApiModelProperty("根据出生日期计算的周岁年龄")
    private Integer age;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getIdCardNo() { return idCardNo; }
    public void setIdCardNo(String idCardNo) { this.idCardNo = idCardNo; }

    public LocalDate getBirthday() { return birthday; }
    public void setBirthday(LocalDate birthday) { this.birthday = birthday; }

    public Integer getSex() { return sex; }
    public void setSex(Integer sex) { this.sex = sex; }

    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }

    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }

    public String getImage() { return image; }
    public void setImage(String image) { this.image = image; }

    public String getIdCardPortraitImg() { return idCardPortraitImg; }
    public void setIdCardPortraitImg(String idCardPortraitImg) { this.idCardPortraitImg = idCardPortraitImg; }

    public String getIdCardNationalEmblemImg() { return idCardNationalEmblemImg; }
    public void setIdCardNationalEmblemImg(String idCardNationalEmblemImg) { this.idCardNationalEmblemImg = idCardNationalEmblemImg; }

    public Integer getAge() { return age; }
    public void setAge(Integer age) { this.age = age; }
}
