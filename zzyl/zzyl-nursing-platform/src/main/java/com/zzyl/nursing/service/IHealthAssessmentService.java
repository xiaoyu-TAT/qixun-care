package com.zzyl.nursing.service;

import com.zzyl.nursing.domain.HealthAssessment;
import com.zzyl.nursing.dto.HealthAssessmentDto;
import java.util.List;
import org.springframework.web.multipart.MultipartFile;

public interface IHealthAssessmentService
{
    List<HealthAssessment> list(String elderName, String riskLevel, Integer admissionStatus);

    HealthAssessment detail(Long id);

    String upload(MultipartFile file, String idCardNo, Long userId);

    Long assess(HealthAssessmentDto form, Long userId, String operator);
}
