package com.zzyl.nursing.domain;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.zzyl.common.core.domain.BaseEntity;
import java.time.LocalDateTime;
import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;

/**
 * 本次入住关联的签约记录。
 *
 * @author zzyl
 */
@ApiModel("入住合同")
public class Contract extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    @ApiModelProperty("入住合同ID")
    private Long id;
    @ApiModelProperty("入住记录ID")
    private Long checkInId;
    @ApiModelProperty("老人ID")
    private Long elderId;
    @ApiModelProperty("老人姓名")
    private String elderName;
    @ApiModelProperty("合同名称")
    private String contractName;
    @ApiModelProperty("合同编号")
    private String contractNumber;
    @ApiModelProperty("已上传的合同文件路径")
    private String agreementPath;
    @ApiModelProperty("丙方姓名")
    private String thirdPartyName;
    @ApiModelProperty("丙方联系电话")
    private String thirdPartyPhone;
    @ApiModelProperty("签约时间（yyyy-MM-dd HH:mm:ss）")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime signDate;
    @ApiModelProperty("合同开始时间（yyyy-MM-dd HH:mm:ss）")
    @JsonFormat(pattern = "uuuu-MM-dd HH:mm:ss")
    private LocalDateTime startDate;
    @ApiModelProperty("合同结束时间（yyyy-MM-dd HH:mm:ss）")
    @JsonFormat(pattern = "uuuu-MM-dd HH:mm:ss")
    private LocalDateTime endDate;
    @ApiModelProperty("合同状态（0未生效，1生效中，2已过期，3已失效）")
    private Integer status;
    @ApiModelProperty("排序号")
    private Integer sortOrder;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getCheckInId() { return checkInId; }
    public void setCheckInId(Long checkInId) { this.checkInId = checkInId; }

    public Long getElderId() { return elderId; }
    public void setElderId(Long elderId) { this.elderId = elderId; }

    public String getElderName() { return elderName; }
    public void setElderName(String elderName) { this.elderName = elderName; }

    public String getContractName() { return contractName; }
    public void setContractName(String contractName) { this.contractName = contractName; }

    public String getContractNumber() { return contractNumber; }
    public void setContractNumber(String contractNumber) { this.contractNumber = contractNumber; }

    public String getAgreementPath() { return agreementPath; }
    public void setAgreementPath(String agreementPath) { this.agreementPath = agreementPath; }

    public String getThirdPartyName() { return thirdPartyName; }
    public void setThirdPartyName(String thirdPartyName) { this.thirdPartyName = thirdPartyName; }

    public String getThirdPartyPhone() { return thirdPartyPhone; }
    public void setThirdPartyPhone(String thirdPartyPhone) { this.thirdPartyPhone = thirdPartyPhone; }

    public LocalDateTime getSignDate() { return signDate; }
    public void setSignDate(LocalDateTime signDate) { this.signDate = signDate; }

    public LocalDateTime getStartDate() { return startDate; }
    public void setStartDate(LocalDateTime startDate) { this.startDate = startDate; }

    public LocalDateTime getEndDate() { return endDate; }
    public void setEndDate(LocalDateTime endDate) { this.endDate = endDate; }

    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }

    public Integer getSortOrder() { return sortOrder; }
    public void setSortOrder(Integer sortOrder) { this.sortOrder = sortOrder; }
}
