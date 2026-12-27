package com.zzyl.nursing.mapper;

import com.zzyl.nursing.domain.HealthAssessment;
import java.util.List;
import org.apache.ibatis.annotations.Param;

/**
 * 长者健康评估快照的保存与脱敏查询。
 *
 * @author zzyl
 */
public interface HealthAssessmentMapper
{
    /**
     * 按长者姓名、风险等级和入住状态查询评估概览。
     *
     * @param elderName 长者姓名关键字
     * @param riskLevel 评估风险等级
     * @param admissionStatus 评估记录中的入住状态
     * @return 按评估时间倒序排列、证件号码已脱敏的评估摘要
     */
    List<HealthAssessment> list(@Param("elderName") String elderName, @Param("riskLevel") String riskLevel,
            @Param("admissionStatus") Integer admissionStatus);

    /**
     * 读取评估摘要、疾病风险、异常分析和系统评分，不返回体检报告路径。
     *
     * @param id 评估记录编号
     * @return 证件号码已脱敏的评估详情，记录不存在时返回 {@code null}
     */
    HealthAssessment detail(Long id);

    /**
     * 保存评估时点的长者资料、体检报告引用和评估结论并回填主键。
     *
     * @param assessment 待保存的健康评估快照
     * @return 新增的评估记录数
     */
    int insert(HealthAssessment assessment);
}
