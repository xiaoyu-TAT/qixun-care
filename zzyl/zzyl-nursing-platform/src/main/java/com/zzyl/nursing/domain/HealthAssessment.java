package com.zzyl.nursing.domain;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.zzyl.common.core.domain.BaseEntity;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 按评估时点保存快照。查询时只返回脱敏证件号，不返回原始附件路径。
 *
 * @author zzyl
 */
public class HealthAssessment extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    private Long id;
    private String elderName;
    private String idCard;
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate birthDate;
    private Integer age;
    private Integer gender;
    private BigDecimal healthScore;
    private String riskLevel;
    private Integer suggestionForAdmission;
    private String nursingLevelName;
    private Integer admissionStatus;
    private String totalCheckDate;
    private String physicalExamInstitution;
    @JsonIgnore
    private String physicalReportUrl;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime assessmentTime;
    private String reportSummary;
    private String diseaseRisk;
    private String abnormalAnalysis;
    private String systemScore;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getElderName() { return elderName; }
    public void setElderName(String elderName) { this.elderName = elderName; }

    public String getIdCard() { return idCard; }
    public void setIdCard(String idCard) { this.idCard = idCard; }

    public LocalDate getBirthDate() { return birthDate; }
    public void setBirthDate(LocalDate birthDate) { this.birthDate = birthDate; }

    public Integer getAge() { return age; }
    public void setAge(Integer age) { this.age = age; }

    public Integer getGender() { return gender; }
    public void setGender(Integer gender) { this.gender = gender; }

    public BigDecimal getHealthScore() { return healthScore; }
    public void setHealthScore(BigDecimal healthScore) { this.healthScore = healthScore; }

    public String getRiskLevel() { return riskLevel; }
    public void setRiskLevel(String riskLevel) { this.riskLevel = riskLevel; }

    public Integer getSuggestionForAdmission() { return suggestionForAdmission; }
    public void setSuggestionForAdmission(Integer suggestionForAdmission) { this.suggestionForAdmission = suggestionForAdmission; }

    public String getNursingLevelName() { return nursingLevelName; }
    public void setNursingLevelName(String nursingLevelName) { this.nursingLevelName = nursingLevelName; }

    public Integer getAdmissionStatus() { return admissionStatus; }
    public void setAdmissionStatus(Integer admissionStatus) { this.admissionStatus = admissionStatus; }

    public String getTotalCheckDate() { return totalCheckDate; }
    public void setTotalCheckDate(String totalCheckDate) { this.totalCheckDate = totalCheckDate; }

    public String getPhysicalExamInstitution() { return physicalExamInstitution; }
    public void setPhysicalExamInstitution(String physicalExamInstitution) { this.physicalExamInstitution = physicalExamInstitution; }

    public String getPhysicalReportUrl() { return physicalReportUrl; }
    public void setPhysicalReportUrl(String physicalReportUrl) { this.physicalReportUrl = physicalReportUrl; }

    public LocalDateTime getAssessmentTime() { return assessmentTime; }
    public void setAssessmentTime(LocalDateTime assessmentTime) { this.assessmentTime = assessmentTime; }

    public String getReportSummary() { return reportSummary; }
    public void setReportSummary(String reportSummary) { this.reportSummary = reportSummary; }

    public String getDiseaseRisk() { return diseaseRisk; }
    public void setDiseaseRisk(String diseaseRisk) { this.diseaseRisk = diseaseRisk; }

    public String getAbnormalAnalysis() { return abnormalAnalysis; }
    public void setAbnormalAnalysis(String abnormalAnalysis) { this.abnormalAnalysis = abnormalAnalysis; }

    public String getSystemScore() { return systemScore; }
    public void setSystemScore(String systemScore) { this.systemScore = systemScore; }
}
