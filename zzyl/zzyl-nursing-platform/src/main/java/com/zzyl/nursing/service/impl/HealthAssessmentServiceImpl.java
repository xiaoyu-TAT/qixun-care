package com.zzyl.nursing.service.impl;

import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.domain.HealthAssessment;
import com.zzyl.nursing.dto.HealthAssessmentDto;
import com.zzyl.nursing.health.HealthReport;
import com.zzyl.nursing.health.HealthReportStore;
import com.zzyl.nursing.health.ReportPrivacy;
import com.zzyl.nursing.health.QianfanClient;
import com.zzyl.nursing.mapper.HealthAssessmentMapper;
import com.zzyl.nursing.service.IHealthAssessmentService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * 校验报告归属，使用脱敏正文评估健康状况并保存护理等级建议。
 *
 * @author zzyl
 */
@Service
public class HealthAssessmentServiceImpl implements IHealthAssessmentService
{
    private static final String ASSESSMENT_NOT_FOUND = "评估记录不存在";
    private static final String ASSESSMENT_SAVE_FAILED = "评估保存失败";
    private static final int EARLIEST_BIRTH_YEAR = 1900;
    private static final BigDecimal MIN_ADMISSION_SCORE = BigDecimal.valueOf(60);

    private static final BigDecimal LEVEL_FOUR_MIN_SCORE = BigDecimal.valueOf(90);
    private static final BigDecimal LEVEL_THREE_MIN_SCORE = BigDecimal.valueOf(80);
    private static final BigDecimal LEVEL_TWO_MIN_SCORE = BigDecimal.valueOf(70);
    private static final BigDecimal LEVEL_ONE_MIN_SCORE = BigDecimal.valueOf(60);
    private static final String LEVEL_FOUR_NAME = "四级护理等级";
    private static final String LEVEL_THREE_NAME = "三级护理等级";
    private static final String LEVEL_TWO_NAME = "二级护理等级";
    private static final String LEVEL_ONE_NAME = "一级护理等级";
    private static final String SPECIAL_CARE_NAME = "特级护理等级";

    private final HealthAssessmentMapper mapper;
    private final HealthReportStore reports;
    private final QianfanClient model;

    public HealthAssessmentServiceImpl(HealthAssessmentMapper mapper, HealthReportStore reports, QianfanClient model)
    {
        this.mapper = mapper;
        this.reports = reports;
        this.model = model;
    }

    @Override
    public List<HealthAssessment> list(String elderName, String riskLevel, Integer admissionStatus)
    {
        return mapper.list(elderName, riskLevel, admissionStatus);
    }

    @Override
    public HealthAssessment detail(Long id)
    {
        HealthAssessment record = mapper.detail(id);
        if (record == null)
        {
            throw new ServiceException(ASSESSMENT_NOT_FOUND);
        }
        return record;
    }

    @Override
    public String upload(MultipartFile file, String idCardNo, Long userId)
    {
        birthDate(idCardNo);
        return reports.upload(file, userId, idCardNo.toUpperCase(Locale.ROOT));
    }

    @Override
    public Long assess(HealthAssessmentDto form, Long userId, String operator)
    {
        LocalDate birthday = birthDate(form.getIdCard());
        String card = form.getIdCard().toUpperCase(Locale.ROOT);
        String url = form.getPhysicalReportUrl();
        String text = reports.claim(userId, url, card);
        boolean saved = false;
        try
        {
            // 模型只接收报告正文，去掉与表单匹配的个人标识。等待模型时不持有数据库连接。
            String content = ReportPrivacy.forModel(text, form.getElderName(), card);
            HealthReport report = model.analyze(content);
            HealthAssessment record = new HealthAssessment();
            record.setElderName(form.getElderName().strip());
            record.setIdCard(card);
            record.setBirthDate(birthday);
            record.setAge(Period.between(birthday, LocalDate.now()).getYears());
            // 评估表使用 0 男 1 女，与入住档案的 sex 编码相反。
            record.setGender(card.charAt(16) % 2 == 1 ? 0 : 1);
            record.setPhysicalExamInstitution(form.getPhysicalExamInstitution().strip());
            record.setPhysicalReportUrl(url);
            record.setHealthScore(report.getHealthScore());
            record.setRiskLevel(report.getRiskLevel());
            record.setSuggestionForAdmission(report.getHealthScore().compareTo(MIN_ADMISSION_SCORE) >= 0 ? 0 : 1);
            record.setNursingLevelName(level(report.getHealthScore()));
            record.setAdmissionStatus(1);
            record.setAssessmentTime(LocalDateTime.now());
            record.setTotalCheckDate(report.getTotalCheckDate());
            record.setReportSummary(report.getReportSummary());
            record.setDiseaseRisk(report.getDiseaseRisk());
            record.setAbnormalAnalysis(report.getAbnormalAnalysis());
            record.setSystemScore(report.getSystemScore());
            record.setCreateBy(operator);
            if (mapper.insert(record) != 1)
            {
                throw new ServiceException(ASSESSMENT_SAVE_FAILED);
            }
            saved = true;
            return record.getId();
        }
        finally
        {
            reports.finish(userId, url, card, text, saved);
        }
    }

    private LocalDate birthDate(String card)
    {
        if (card == null || !card.matches(HealthAssessmentDto.ID_CARD_PATTERN))
        {
            throw new ServiceException(HealthAssessmentDto.INVALID_ID_CARD);
        }
        try
        {
            LocalDate birthday = LocalDate.parse(card.substring(6, 14), DateTimeFormatter.BASIC_ISO_DATE);
            if (birthday.getYear() >= EARLIEST_BIRTH_YEAR && !birthday.isAfter(LocalDate.now()))
            {
                return birthday;
            }
        }
        catch (DateTimeParseException ignored)
        {
            // 不在异常消息中回显身份证信息。
        }
        throw new ServiceException("请检查身份证中的出生日期");
    }

    static String level(BigDecimal score)
    {
        if (score.compareTo(LEVEL_FOUR_MIN_SCORE) >= 0)
        {
            return LEVEL_FOUR_NAME;
        }
        if (score.compareTo(LEVEL_THREE_MIN_SCORE) >= 0)
        {
            return LEVEL_THREE_NAME;
        }
        if (score.compareTo(LEVEL_TWO_MIN_SCORE) >= 0)
        {
            return LEVEL_TWO_NAME;
        }
        if (score.compareTo(LEVEL_ONE_MIN_SCORE) >= 0)
        {
            return LEVEL_ONE_NAME;
        }
        return SPECIAL_CARE_NAME;
    }
}
