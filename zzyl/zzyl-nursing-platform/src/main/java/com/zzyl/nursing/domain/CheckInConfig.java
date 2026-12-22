package com.zzyl.nursing.domain;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.LocalDateTime;
import com.zzyl.common.core.domain.BaseEntity;
import java.math.BigDecimal;

/** 入住费用快照。 */
public class CheckInConfig extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    private Long id;
    private Long checkInId;
    private Long nursingLevelId;
    private String nursingLevelName;
    @JsonFormat(pattern = "uuuu-MM-dd HH:mm:ss")
    private LocalDateTime feeStartDate;
    @JsonFormat(pattern = "uuuu-MM-dd HH:mm:ss")
    private LocalDateTime feeEndDate;
    private BigDecimal deposit;
    private BigDecimal nursingFee;
    private BigDecimal bedFee;
    private BigDecimal insurancePayment;
    private BigDecimal governmentSubsidy;
    private BigDecimal otherFees;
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
