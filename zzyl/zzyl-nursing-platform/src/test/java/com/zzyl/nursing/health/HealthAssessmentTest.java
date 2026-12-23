package com.zzyl.nursing.health;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.domain.HealthAssessment;
import com.zzyl.nursing.dto.HealthAssessmentDto;
import com.zzyl.nursing.mapper.HealthAssessmentMapper;
import com.zzyl.nursing.service.impl.HealthAssessmentServiceImpl;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.multipart.MultipartFile;

class HealthAssessmentTest
{
    private static final String URL = "/common/attachments/local/health-report/2025/01/" + "a".repeat(32) + ".pdf";
    private static final String REDACTED = "*** *** 教学指标";
    private final HealthReportStore reports = mock(HealthReportStore.class);
    private final QianfanClient model = mock(QianfanClient.class);
    private final HealthAssessmentMapper mapper = mock(HealthAssessmentMapper.class);
    private final HealthAssessmentServiceImpl service = new HealthAssessmentServiceImpl(mapper, reports, model);

    private HealthAssessmentDto form(String card)
    {
        HealthAssessmentDto form = new HealthAssessmentDto();
        form.setElderName(" 示例甲 ");
        form.setIdCard(card);
        form.setPhysicalReportUrl(URL);
        form.setPhysicalExamInstitution(" 教学机构 ");
        return form;
    }

    @ParameterizedTest
    @CsvSource({
        "59.99, 特级护理等级, 1, 001x, 0",
        "60, 一级护理等级, 0, 0028, 1",
        "70, 二级护理等级, 0, 001x, 0",
        "80, 三级护理等级, 0, 0028, 1",
        "90, 四级护理等级, 0, 001x, 0",
        "100, 四级护理等级, 0, 0028, 1"
    })
    void savesAssessmentAtScoreBoundaries(String score, String level, int suggestion, String suffix, int gender)
    {
        // 使用虚构地区码，交替覆盖男女及小写校验位。
        String card = "00000019500101" + suffix;
        String normalized = card.toUpperCase(Locale.ROOT);
        String text = "示例甲 " + card + " 教学指标";
        when(reports.claim(5L, URL, normalized)).thenReturn(text);
        HealthReport report = mock(HealthReport.class);
        when(report.getHealthScore()).thenReturn(new BigDecimal(score));
        when(report.getRiskLevel()).thenReturn("caution");
        when(report.getReportSummary()).thenReturn("教学总结");
        when(report.getTotalCheckDate()).thenReturn("2025-01-02");
        when(report.getAbnormalAnalysis()).thenReturn("[]");
        when(report.getDiseaseRisk()).thenReturn("{\"healthy\":80,\"caution\":20}");
        when(report.getSystemScore()).thenReturn("{\"immuneSystem\":80}");
        when(model.analyze(REDACTED)).thenReturn(report);
        when(mapper.insert(any())).thenAnswer(call -> {
            HealthAssessment row = call.getArgument(0);
            assertEquals("示例甲", row.getElderName());
            assertEquals(normalized, row.getIdCard());
            assertEquals(LocalDate.of(1950, 1, 1), row.getBirthDate());
            assertEquals(row.getAssessmentTime().getYear() - 1950, row.getAge());
            assertEquals(gender, row.getGender());
            assertEquals("教学机构", row.getPhysicalExamInstitution());
            assertEquals(URL, row.getPhysicalReportUrl());
            assertEquals("operator", row.getCreateBy());
            assertEquals(1, row.getAdmissionStatus());
            assertEquals(level, row.getNursingLevelName());
            assertEquals(suggestion, row.getSuggestionForAdmission());
            assertEquals(report.getHealthScore(), row.getHealthScore());
            assertEquals(report.getRiskLevel(), row.getRiskLevel());
            assertEquals(report.getReportSummary(), row.getReportSummary());
            assertEquals(report.getTotalCheckDate(), row.getTotalCheckDate());
            assertEquals(report.getDiseaseRisk(), row.getDiseaseRisk());
            assertEquals(report.getSystemScore(), row.getSystemScore());
            assertEquals(report.getAbnormalAnalysis(), row.getAbnormalAnalysis());
            row.setId(42L);
            return 1;
        });
        assertEquals(42L, service.assess(form(card), 5L, "operator"));
        verify(model).analyze(REDACTED);
        verify(mapper).insert(any());
        verify(reports).finish(5L, URL, normalized, text, true);
    }

    @Test
    void modelFailureReleasesOriginalReportForRetry()
    {
        String card = "00000019500101001X";
        String text = "示例甲 " + card + " 教学指标";
        when(reports.claim(5L, URL, card)).thenReturn(text);
        when(model.analyze(REDACTED)).thenThrow(new ServiceException("服务暂不可用"));
        assertThrows(ServiceException.class, () -> service.assess(form(card), 5L, "operator"));
        verify(reports).finish(5L, URL, card, text, false);
        verifyNoInteractions(mapper);
    }

    @ParameterizedTest
    @ValueSource(strings = {"123", "00000019500229005X", "00000029990101001X"})
    void rejectsMalformedImpossibleAndFutureDatesBeforeUpload(String card)
    {
        MultipartFile file = mock(MultipartFile.class);
        assertThrows(ServiceException.class, () -> service.upload(file, card, 5L));
        verifyNoInteractions(reports, model, mapper);
    }
}
