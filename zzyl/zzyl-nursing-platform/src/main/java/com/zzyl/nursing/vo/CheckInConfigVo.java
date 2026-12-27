package com.zzyl.nursing.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.LocalDateTime;
import com.zzyl.nursing.domain.CheckInConfig;
import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;

/**
 * 按入住记录还原床位、期限和费用。
 *
 * @author zzyl
 */
@ApiModel("入住配置详情")
public class CheckInConfigVo extends CheckInConfig
{
    @ApiModelProperty("入住开始时间（yyyy-MM-dd HH:mm:ss）")
    @JsonFormat(pattern = "uuuu-MM-dd HH:mm:ss")
    private LocalDateTime startDate;
    @ApiModelProperty("入住结束时间（yyyy-MM-dd HH:mm:ss）")
    @JsonFormat(pattern = "uuuu-MM-dd HH:mm:ss")
    private LocalDateTime endDate;
    @ApiModelProperty("床位编号")
    private String bedNumber;
    @ApiModelProperty("入住费用发票图片引用")
    private String invoiceImage;

    public LocalDateTime getStartDate() { return startDate; }
    public void setStartDate(LocalDateTime startDate) { this.startDate = startDate; }

    public LocalDateTime getEndDate() { return endDate; }
    public void setEndDate(LocalDateTime endDate) { this.endDate = endDate; }

    public String getBedNumber() { return bedNumber; }
    public void setBedNumber(String bedNumber) { this.bedNumber = bedNumber; }

    public String getInvoiceImage() { return invoiceImage; }
    public void setInvoiceImage(String invoiceImage) { this.invoiceImage = invoiceImage; }
}
