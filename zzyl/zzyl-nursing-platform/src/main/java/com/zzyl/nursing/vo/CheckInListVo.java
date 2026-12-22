package com.zzyl.nursing.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.LocalDateTime;

/** 入住列表不加载家属、证件图片和合同内容。 */
public class CheckInListVo
{
    private Long id;
    private String elderName;
    private String elderIdCardNo;
    private String bedNumber;
    private String nursingLevelName;
    @JsonFormat(pattern = "uuuu-MM-dd HH:mm:ss")
    private LocalDateTime checkInStartTime;
    @JsonFormat(pattern = "uuuu-MM-dd HH:mm:ss")
    private LocalDateTime checkInEndTime;
    private String applicat;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getElderName() { return elderName; }
    public void setElderName(String elderName) { this.elderName = elderName; }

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
