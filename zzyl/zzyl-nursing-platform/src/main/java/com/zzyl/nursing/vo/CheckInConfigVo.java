package com.zzyl.nursing.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.LocalDateTime;
import com.zzyl.nursing.domain.CheckInConfig;

/** 按入住记录还原床位、期限和费用。 */
public class CheckInConfigVo extends CheckInConfig
{
    @JsonFormat(pattern = "uuuu-MM-dd HH:mm:ss")
    private LocalDateTime startDate;
    @JsonFormat(pattern = "uuuu-MM-dd HH:mm:ss")
    private LocalDateTime endDate;
    private String bedNumber;

    public LocalDateTime getStartDate() { return startDate; }
    public void setStartDate(LocalDateTime startDate) { this.startDate = startDate; }

    public LocalDateTime getEndDate() { return endDate; }
    public void setEndDate(LocalDateTime endDate) { this.endDate = endDate; }

    public String getBedNumber() { return bedNumber; }
    public void setBedNumber(String bedNumber) { this.bedNumber = bedNumber; }
}
