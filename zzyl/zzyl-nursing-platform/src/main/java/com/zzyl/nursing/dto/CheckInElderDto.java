package com.zzyl.nursing.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.zzyl.common.utils.file.AttachmentPaths;
import java.time.LocalDate;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.PastOrPresent;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;

/** 年龄按生日计算，性别按入住表单约定 1 男、0 女。 */
public class CheckInElderDto
{
    @NotBlank(message = "请填写老人姓名")
    @Size(max = 50, message = "老人姓名过长")
    private String name;

    @NotBlank(message = "请填写身份证号")
    @Pattern(regexp = "[0-9]{17}[0-9Xx]", message = "身份证号应为18位")
    private String idCardNo;

    @NotNull(message = "请选择出生日期")
    @PastOrPresent(message = "出生日期不能晚于今天")
    @JsonFormat(pattern = "uuuu-MM-dd")
    private LocalDate birthday;

    private Integer age;

    @NotNull(message = "请选择性别")
    @Min(0)
    @Max(1)
    private Integer sex;

    @NotBlank(message = "请填写老人联系电话")
    @Pattern(regexp = "[+]?[0-9][0-9 -]{5,18}", message = "老人联系电话格式不正确")
    private String phone;

    @NotBlank(message = "请填写家庭住址")
    @Size(max = 255, message = "家庭住址过长")
    private String address;

    @Pattern(regexp = "^$|" + AttachmentPaths.PHOTO, message = "请上传老人照片")
    private String image;

    @Pattern(regexp = "^$|" + AttachmentPaths.IDENTITY, message = "请上传身份证人像面")
    private String idCardPortraitImg;

    @Pattern(regexp = "^$|" + AttachmentPaths.IDENTITY, message = "请上传身份证国徽面")
    private String idCardNationalEmblemImg;

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getIdCardNo() { return idCardNo; }
    public void setIdCardNo(String idCardNo) { this.idCardNo = idCardNo; }

    public LocalDate getBirthday() { return birthday; }
    public void setBirthday(LocalDate birthday) { this.birthday = birthday; }

    public Integer getAge() { return age; }
    public void setAge(Integer age) { this.age = age; }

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
}
