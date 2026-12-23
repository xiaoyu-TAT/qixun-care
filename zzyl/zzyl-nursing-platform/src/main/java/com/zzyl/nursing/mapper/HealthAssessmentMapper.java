package com.zzyl.nursing.mapper;

import com.zzyl.nursing.domain.HealthAssessment;
import java.util.List;
import org.apache.ibatis.annotations.Param;

public interface HealthAssessmentMapper
{
    List<HealthAssessment> list(@Param("elderName") String elderName, @Param("riskLevel") String riskLevel,
            @Param("admissionStatus") Integer admissionStatus);

    HealthAssessment detail(Long id);

    int insert(HealthAssessment assessment);
}
