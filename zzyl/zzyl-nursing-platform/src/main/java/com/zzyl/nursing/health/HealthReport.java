package com.zzyl.nursing.health;

import com.fasterxml.jackson.databind.JsonNode;
import com.zzyl.common.exception.ServiceException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Set;

/**
 * 校验千帆生成的结构化结果，缺失的指标不能按零分处理。
 *
 * @author zzyl
 */
public class HealthReport
{
    private static final Set<String> RISKS = Set.of("healthy", "caution", "risk", "danger", "severeDanger");
    private static final Set<String> SYSTEMS = Set.of("breathingSystem", "digestiveSystem", "endocrineSystem",
        "immuneSystem", "circulatorySystem", "urinarySystem", "motionSystem", "senseSystem");
    private static final Set<String> ITEMS = Set.of("conclusion", "examinationItem", "result", "referenceValue",
        "unit", "interpret", "advice");
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final BigDecimal RISK_TOTAL_TOLERANCE = new BigDecimal("0.02");
    private static final int CHECK_DATE_LENGTH = 10;
    private static final int MAX_SCORE_SCALE = 2;
    private static final int MAX_REPORT_FIELD_BYTES = 65535;

    private final String totalCheckDate;
    private final BigDecimal healthScore;
    private final String riskLevel;
    private final String diseaseRisk;
    private final String abnormalAnalysis;
    private final String systemScore;
    private final String reportSummary;

    HealthReport(JsonNode report)
    {
        totalCheckDate = text(report, "totalCheckDate");
        try
        {
            if (totalCheckDate.length() != CHECK_DATE_LENGTH || LocalDate.parse(totalCheckDate).getYear() < 1)
            {
                throw invalid();
            }
        }
        catch (DateTimeParseException e)
        {
            throw invalid();
        }
        JsonNode assessment = report.path("healthAssessment");
        healthScore = score(assessment.path("healthIndex"));
        riskLevel = text(assessment, "riskLevel");
        if (!RISKS.contains(riskLevel))
        {
            throw invalid();
        }

        JsonNode distribution = report.path("riskDistribution");
        if (distribution.size() != RISKS.size())
        {
            throw invalid();
        }
        BigDecimal total = BigDecimal.ZERO;
        for (String risk : RISKS)
        {
            total = total.add(score(distribution.path(risk)));
        }
        // 五个百分比各自四舍五入到两位小数，总和最多偏差 0.02。
        if (total.subtract(HUNDRED).abs().compareTo(RISK_TOTAL_TOLERANCE) > 0)
        {
            throw invalid();
        }
        diseaseRisk = distribution.toString();

        JsonNode systems = report.path("systemScore");
        if (systems.size() != SYSTEMS.size())
        {
            throw invalid();
        }
        for (String system : SYSTEMS)
        {
            if (score(systems.path(system)).scale() > 0)
            {
                throw invalid();
            }
        }
        systemScore = systems.toString();

        JsonNode abnormalities = report.path("abnormalData");
        if (!abnormalities.isArray())
        {
            throw invalid();
        }
        for (JsonNode item : abnormalities)
        {
            if (item.size() != ITEMS.size())
            {
                throw invalid();
            }
            for (String field : ITEMS)
            {
                text(item, field);
            }
        }
        abnormalAnalysis = abnormalities.toString();
        reportSummary = text(report, "summarize");
        if (abnormalAnalysis.getBytes(StandardCharsets.UTF_8).length > MAX_REPORT_FIELD_BYTES
            || reportSummary.getBytes(StandardCharsets.UTF_8).length > MAX_REPORT_FIELD_BYTES)
        {
            throw invalid();
        }
    }

    private static String text(JsonNode object, String field)
    {
        String value = object.path(field).textValue();
        if (value == null || value.isBlank())
        {
            throw invalid();
        }
        return value.strip();
    }

    private static BigDecimal score(JsonNode value)
    {
        if (!value.isNumber())
        {
            throw invalid();
        }
        BigDecimal number = value.decimalValue();
        if (number.signum() < 0 || number.compareTo(HUNDRED) > 0 || number.scale() > MAX_SCORE_SCALE)
        {
            throw invalid();
        }
        return number;
    }

    private static ServiceException invalid()
    {
        return new ServiceException("评估结果不完整或指标超出范围，请核对体检报告后重试");
    }

    public String getTotalCheckDate() { return totalCheckDate; }
    public BigDecimal getHealthScore() { return healthScore; }
    public String getRiskLevel() { return riskLevel; }
    public String getDiseaseRisk() { return diseaseRisk; }
    public String getAbnormalAnalysis() { return abnormalAnalysis; }
    public String getSystemScore() { return systemScore; }
    public String getReportSummary() { return reportSummary; }
}
