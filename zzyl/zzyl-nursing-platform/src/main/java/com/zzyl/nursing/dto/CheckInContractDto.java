package com.zzyl.nursing.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.zzyl.common.utils.file.AttachmentPaths;
import java.time.LocalDateTime;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;
import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;

/**
 * 合同编号和生效状态在办理时生成。
 *
 * @author zzyl
 */
@ApiModel("签约信息")
public class CheckInContractDto
{
    @ApiModelProperty("合同名称")
    @NotBlank(message = "请填写合同名称")
    @Size(max = 100, message = "合同名称过长")
    private String contractName;

    @ApiModelProperty("签约时间（yyyy-MM-dd HH:mm:ss）")
    @NotNull(message = "请选择签约日期")
    @JsonFormat(pattern = "uuuu-MM-dd HH:mm:ss")
    private LocalDateTime signDate;

    @ApiModelProperty("丙方姓名")
    @NotBlank(message = "请填写丙方姓名")
    @Size(max = 50, message = "丙方姓名过长")
    private String thirdPartyName;

    @ApiModelProperty("丙方联系电话")
    @NotBlank(message = "请填写丙方电话")
    @Pattern(regexp = "[+]?[0-9][0-9 -]{5,18}", message = "丙方电话格式不正确")
    private String thirdPartyPhone;

    @ApiModelProperty("已上传的合同文件路径")
    @NotBlank(message = "请上传合同文件")
    @Pattern(regexp = AttachmentPaths.CONTRACT, message = "请使用合同目录中的附件")
    private String agreementPath;

    public String getContractName() { return contractName; }
    public void setContractName(String contractName) { this.contractName = contractName; }

    public LocalDateTime getSignDate() { return signDate; }
    public void setSignDate(LocalDateTime signDate) { this.signDate = signDate; }

    public String getThirdPartyName() { return thirdPartyName; }
    public void setThirdPartyName(String thirdPartyName) { this.thirdPartyName = thirdPartyName; }

    public String getThirdPartyPhone() { return thirdPartyPhone; }
    public void setThirdPartyPhone(String thirdPartyPhone) { this.thirdPartyPhone = thirdPartyPhone; }

    public String getAgreementPath() { return agreementPath; }
    public void setAgreementPath(String agreementPath) { this.agreementPath = agreementPath; }
}
