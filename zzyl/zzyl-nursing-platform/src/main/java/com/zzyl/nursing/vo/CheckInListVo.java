package com.zzyl.nursing.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;

/**
 * 入住列表不加载家属、证件图片和合同内容。
 *
 * @author zzyl
 */
@ApiModel("在住老人列表项")
public class CheckInListVo
{
    @Getter @Setter
    private String stayState;
    @Getter @Setter
    private Integer daysLeft;
    @ApiModelProperty("入住记录ID")
    private Long id;
    @ApiModelProperty("老人姓名")
    private String elderName;
    @ApiModelProperty("有入住详情权限时返回的老人头像")
    private String image;
    @ApiModelProperty("脱敏后的老人身份证号")
    private String elderIdCardNo;
    @ApiModelProperty("床位编号")
    private String bedNumber;
    @ApiModelProperty("护理等级名称")
    private String nursingLevelName;
    @ApiModelProperty("入住开始时间（yyyy-MM-dd HH:mm:ss）")
    @JsonFormat(pattern = "uuuu-MM-dd HH:mm:ss")
    private LocalDateTime checkInStartTime;
    @ApiModelProperty("入住结束时间（yyyy-MM-dd HH:mm:ss）")
    @JsonFormat(pattern = "uuuu-MM-dd HH:mm:ss")
    private LocalDateTime checkInEndTime;
    @ApiModelProperty("入住办理人账号")
    private String applicat;
    @ApiModelProperty("入住办理时间（yyyy-MM-dd HH:mm:ss）")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getElderName() { return elderName; }
    public void setElderName(String elderName) { this.elderName = elderName; }

    public String getImage() { return image; }
    public void setImage(String image) { this.image = image; }

    public String getElderIdCardNo() { return elderIdCardNo; }
    public void setElderIdCardNo(String elderIdCardNo) { this.elderIdCardNo = elderIdCardNo; }

    public String getBedNumber() { return bedNumber; }
    public void setBedNumber(String bedNumber) { this.bedNumber = bedNumber; }

    public String getNursingLevelName() { return nursingLevelName; }
    public void setNursingLevelName(String nursingLevelName) { this.nursingLevelName = nursingLevelName; }

    public LocalDateTime getCheckInStartTime() { return checkInStartTime; }
    public void setCheckInStartTime(LocalDateTime checkInStartTime) { this.checkInStartTime = checkInStartTime; }

    public LocalDateTime getCheckInEndTime() { return checkInEndTime; }
    public void setCheckInEndTime(LocalDateTime checkInEndTime) { this.checkInEndTime = checkInEndTime; }

    public String getApplicat() { return applicat; }
    public void setApplicat(String applicat) { this.applicat = applicat; }

    public LocalDateTime getCreateTime() { return createTime; }
    public void setCreateTime(LocalDateTime createTime) { this.createTime = createTime; }
}
