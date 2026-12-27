package com.zzyl.nursing.domain;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.LocalDateTime;
import com.zzyl.common.core.domain.BaseEntity;
import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;

/**
 * 入住快照，remark 仅存本次家属信息。
 *
 * @author zzyl
 */
@ApiModel("入住记录")
public class CheckIn extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    @ApiModelProperty("入住记录ID")
    private Long id;
    @ApiModelProperty("老人姓名")
    private String elderName;
    @ApiModelProperty("老人ID")
    private Long elderId;
    @ApiModelProperty("老人身份证号（18位）")
    private String idCardNo;
    @ApiModelProperty("入住开始时间（yyyy-MM-dd HH:mm:ss）")
    @JsonFormat(pattern = "uuuu-MM-dd HH:mm:ss")
    private LocalDateTime startDate;
    @ApiModelProperty("入住结束时间（yyyy-MM-dd HH:mm:ss）")
    @JsonFormat(pattern = "uuuu-MM-dd HH:mm:ss")
    private LocalDateTime endDate;
    @ApiModelProperty("护理等级名称")
    private String nursingLevelName;
    @ApiModelProperty("床位ID")
    private Long bedId;
    @ApiModelProperty("床位编号")
    private String bedNumber;
    @ApiModelProperty("入住状态（0已入住，1已退住）")
    private Integer status;
    @ApiModelProperty("排序号")
    private Integer sortOrder;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getElderName() { return elderName; }
    public void setElderName(String elderName) { this.elderName = elderName; }

    public Long getElderId() { return elderId; }
    public void setElderId(Long elderId) { this.elderId = elderId; }

    public String getIdCardNo() { return idCardNo; }
    public void setIdCardNo(String idCardNo) { this.idCardNo = idCardNo; }

    public LocalDateTime getStartDate() { return startDate; }
    public void setStartDate(LocalDateTime startDate) { this.startDate = startDate; }

    public LocalDateTime getEndDate() { return endDate; }
    public void setEndDate(LocalDateTime endDate) { this.endDate = endDate; }

    public String getNursingLevelName() { return nursingLevelName; }
    public void setNursingLevelName(String nursingLevelName) { this.nursingLevelName = nursingLevelName; }

    public Long getBedId() { return bedId; }
    public void setBedId(Long bedId) { this.bedId = bedId; }

    public String getBedNumber() { return bedNumber; }
    public void setBedNumber(String bedNumber) { this.bedNumber = bedNumber; }

    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }

    public Integer getSortOrder() { return sortOrder; }
    public void setSortOrder(Integer sortOrder) { this.sortOrder = sortOrder; }
}
