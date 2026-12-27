package com.zzyl.nursing.domain;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.LocalDateTime;
import com.zzyl.common.core.domain.BaseEntity;
import java.math.BigDecimal;
import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;

/**
 * 入住费用快照。
 *
 * @author zzyl
 */
@ApiModel("入住费用配置")
public class CheckInConfig extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    @ApiModelProperty("入住费用配置ID")
    private Long id;
    @ApiModelProperty("入住记录ID")
    private Long checkInId;
    @ApiModelProperty("护理等级ID")
    private Long nursingLevelId;
    @ApiModelProperty("护理等级名称")
    private String nursingLevelName;
    @ApiModelProperty("计费开始时间（yyyy-MM-dd HH:mm:ss）")
    @JsonFormat(pattern = "uuuu-MM-dd HH:mm:ss")
    private LocalDateTime feeStartDate;
    @ApiModelProperty("计费结束时间（yyyy-MM-dd HH:mm:ss）")
    @JsonFormat(pattern = "uuuu-MM-dd HH:mm:ss")
    private LocalDateTime feeEndDate;
    @ApiModelProperty("押金（元）")
    private BigDecimal deposit;
    @ApiModelProperty("每月护理费（元）")
    private BigDecimal nursingFee;
    @ApiModelProperty("每月床位费（元）")
    private BigDecimal bedFee;
    @ApiModelProperty("每月医保支付金额（元）")
    private BigDecimal insurancePayment;
    @ApiModelProperty("每月政府补贴（元）")
    private BigDecimal governmentSubsidy;
    @ApiModelProperty("每月其他费用（元）")
    private BigDecimal otherFees;
    @ApiModelProperty("排序号")
    private Integer sortOrder;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getCheckInId() { return checkInId; }
    public void setCheckInId(Long checkInId) { this.checkInId = checkInId; }

    public Long getNursingLevelId() { return nursingLevelId; }
    public void setNursingLevelId(Long nursingLevelId) { this.nursingLevelId = nursingLevelId; }

    public String getNursingLevelName() { return nursingLevelName; }
    public void setNursingLevelName(String nursingLevelName) { this.nursingLevelName = nursingLevelName; }

    public LocalDateTime getFeeStartDate() { return feeStartDate; }
    public void setFeeStartDate(LocalDateTime feeStartDate) { this.feeStartDate = feeStartDate; }

    public LocalDateTime getFeeEndDate() { return feeEndDate; }
    public void setFeeEndDate(LocalDateTime feeEndDate) { this.feeEndDate = feeEndDate; }

    public BigDecimal getDeposit() { return deposit; }
    public void setDeposit(BigDecimal deposit) { this.deposit = deposit; }

    public BigDecimal getNursingFee() { return nursingFee; }
    public void setNursingFee(BigDecimal nursingFee) { this.nursingFee = nursingFee; }

    public BigDecimal getBedFee() { return bedFee; }
    public void setBedFee(BigDecimal bedFee) { this.bedFee = bedFee; }

    public BigDecimal getInsurancePayment() { return insurancePayment; }
    public void setInsurancePayment(BigDecimal insurancePayment) { this.insurancePayment = insurancePayment; }

    public BigDecimal getGovernmentSubsidy() { return governmentSubsidy; }
    public void setGovernmentSubsidy(BigDecimal governmentSubsidy) { this.governmentSubsidy = governmentSubsidy; }

    public BigDecimal getOtherFees() { return otherFees; }
    public void setOtherFees(BigDecimal otherFees) { this.otherFees = otherFees; }

    public Integer getSortOrder() { return sortOrder; }
    public void setSortOrder(Integer sortOrder) { this.sortOrder = sortOrder; }
}
