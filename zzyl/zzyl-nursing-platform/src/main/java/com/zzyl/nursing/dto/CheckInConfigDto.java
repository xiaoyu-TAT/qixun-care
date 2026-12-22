package com.zzyl.nursing.dto;

import java.time.LocalDateTime;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.math.BigDecimal;
import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.Digits;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Positive;

/** 等级名称、费用和床位归属在服务端再次核对。 */
public class CheckInConfigDto
{
    @NotNull(message = "请选择入住开始日期")
    @JsonFormat(pattern = "uuuu-MM-dd HH:mm:ss")
    private LocalDateTime startDate;

    @NotNull(message = "请选择入住结束日期")
    @JsonFormat(pattern = "uuuu-MM-dd HH:mm:ss")
    private LocalDateTime endDate;

    @NotNull(message = "请选择费用开始日期")
    @JsonFormat(pattern = "uuuu-MM-dd HH:mm:ss")
    private LocalDateTime feeStartDate;

    @NotNull(message = "请选择费用结束日期")
    @JsonFormat(pattern = "uuuu-MM-dd HH:mm:ss")
    private LocalDateTime feeEndDate;

    @NotNull(message = "请选择护理等级")
    @Positive(message = "护理等级编号无效")
    private Long nursingLevelId;

    @NotNull(message = "请选择床位")
    @Positive(message = "床位编号无效")
    private Long bedId;

    @Digits(integer = 8, fraction = 2, message = "押金最多八位整数和两位小数")
    @DecimalMin(value = "0", message = "押金不能为负数")
    private BigDecimal deposit;

    @Digits(integer = 8, fraction = 2, message = "护理费最多八位整数和两位小数")
    @DecimalMin(value = "0", message = "护理费不能为负数")
    private BigDecimal nursingFee;

    @Digits(integer = 8, fraction = 2, message = "床位费最多八位整数和两位小数")
    @DecimalMin(value = "0", message = "床位费不能为负数")
    private BigDecimal bedFee;

    @Digits(integer = 8, fraction = 2, message = "其他费用最多八位整数和两位小数")
    @DecimalMin(value = "0", message = "其他费用不能为负数")
    private BigDecimal otherFees;

    @Digits(integer = 8, fraction = 2, message = "医保支付最多八位整数和两位小数")
    @DecimalMin(value = "0", message = "医保支付不能为负数")
    private BigDecimal insurancePayment;

    @Digits(integer = 8, fraction = 2, message = "政府补贴最多八位整数和两位小数")
    @DecimalMin(value = "0", message = "政府补贴不能为负数")
    private BigDecimal governmentSubsidy;

    private Long roomId;
    private Long floorId;
    private String nursingLevelName;
    private String floorName;
    private String code;

    public LocalDateTime getStartDate() { return startDate; }
    public void setStartDate(LocalDateTime startDate) { this.startDate = startDate; }

    public LocalDateTime getEndDate() { return endDate; }
    public void setEndDate(LocalDateTime endDate) { this.endDate = endDate; }

    public LocalDateTime getFeeStartDate() { return feeStartDate; }
    public void setFeeStartDate(LocalDateTime feeStartDate) { this.feeStartDate = feeStartDate; }

    public LocalDateTime getFeeEndDate() { return feeEndDate; }
    public void setFeeEndDate(LocalDateTime feeEndDate) { this.feeEndDate = feeEndDate; }

    public Long getNursingLevelId() { return nursingLevelId; }
    public void setNursingLevelId(Long nursingLevelId) { this.nursingLevelId = nursingLevelId; }

    public Long getBedId() { return bedId; }
    public void setBedId(Long bedId) { this.bedId = bedId; }

    public BigDecimal getDeposit() { return deposit; }
    public void setDeposit(BigDecimal deposit) { this.deposit = deposit; }

    public BigDecimal getNursingFee() { return nursingFee; }
    public void setNursingFee(BigDecimal nursingFee) { this.nursingFee = nursingFee; }

    public BigDecimal getBedFee() { return bedFee; }
    public void setBedFee(BigDecimal bedFee) { this.bedFee = bedFee; }

    public BigDecimal getOtherFees() { return otherFees; }
    public void setOtherFees(BigDecimal otherFees) { this.otherFees = otherFees; }

    public BigDecimal getInsurancePayment() { return insurancePayment; }
    public void setInsurancePayment(BigDecimal insurancePayment) { this.insurancePayment = insurancePayment; }

    public BigDecimal getGovernmentSubsidy() { return governmentSubsidy; }
    public void setGovernmentSubsidy(BigDecimal governmentSubsidy) { this.governmentSubsidy = governmentSubsidy; }

    public Long getRoomId() { return roomId; }
    public void setRoomId(Long roomId) { this.roomId = roomId; }

    public Long getFloorId() { return floorId; }
    public void setFloorId(Long floorId) { this.floorId = floorId; }

    public String getNursingLevelName() { return nursingLevelName; }
    public void setNursingLevelName(String nursingLevelName) { this.nursingLevelName = nursingLevelName; }

    public String getFloorName() { return floorName; }
    public void setFloorName(String floorName) { this.floorName = floorName; }

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
}
