package com.zzyl.nursing.dto;

import com.zzyl.common.utils.file.AttachmentPaths;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;

public class HealthAssessmentDto
{
    @NotBlank(message = "请填写老人姓名")
    @Size(max = 50, message = "姓名最多50个字")
    private String elderName;

    @NotBlank(message = "请填写身份证号")
    @Pattern(regexp = "[0-9]{17}[0-9Xx]", message = "身份证号应为18位")
    private String idCard;

    @NotBlank(message = "请填写体检机构")
    @Size(max = 100, message = "体检机构最多100个字")
    private String physicalExamInstitution;

    @NotBlank(message = "请上传体检报告")
    @Pattern(regexp = AttachmentPaths.HEALTH_REPORT, message = "请重新上传体检报告")
    private String physicalReportUrl;

    public String getElderName() { return elderName; }
    public void setElderName(String elderName) { this.elderName = elderName; }

    public String getIdCard() { return idCard; }
    public void setIdCard(String idCard) { this.idCard = idCard; }

    public String getPhysicalExamInstitution() { return physicalExamInstitution; }
    public void setPhysicalExamInstitution(String physicalExamInstitution) { this.physicalExamInstitution = physicalExamInstitution; }

    public String getPhysicalReportUrl() { return physicalReportUrl; }
    public void setPhysicalReportUrl(String physicalReportUrl) { this.physicalReportUrl = physicalReportUrl; }
}
