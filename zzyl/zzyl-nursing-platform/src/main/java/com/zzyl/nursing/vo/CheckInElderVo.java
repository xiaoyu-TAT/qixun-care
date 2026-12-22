package com.zzyl.nursing.vo;

import java.time.LocalDate;

/** 已授权查看的老人基本信息。 */
public class CheckInElderVo
{
    private Long id;
    private String name;
    private String idCardNo;
    private LocalDate birthday;
    private Integer sex;
    private String phone;
    private String address;
    private String image;
    private String idCardPortraitImg;
    private String idCardNationalEmblemImg;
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
