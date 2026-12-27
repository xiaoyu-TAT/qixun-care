package com.zzyl.nursing.service;

import com.zzyl.nursing.domain.HealthAssessment;
import com.zzyl.nursing.dto.HealthAssessmentDto;
import java.util.List;
import org.springframework.web.multipart.MultipartFile;

/**
 * 管理体检报告的上传、健康评估和评估记录查询。
 *
 * @author zzyl
 */
public interface IHealthAssessmentService
{
    /**
     * 按老人和风险情况查询健康评估，最近评估的记录排在前面。
     *
     * @param elderName 老人姓名，支持部分匹配
     * @param riskLevel 风险等级
     * @param admissionStatus 入住状态
     * @return 隐去完整证件号和原始附件路径的评估摘要
     */
    List<HealthAssessment> list(String elderName, String riskLevel, Integer admissionStatus);

    /**
     * 查询指定评估的健康评分、疾病风险和异常分析。
     *
     * @param id 评估记录编号
     * @return 证件号已脱敏的评估详情
     */
    HealthAssessment detail(Long id);

    /**
     * 解析并保存体检报告，将待评估的正文与上传人和老人身份关联。
     *
     * @param file 体检报告文件
     * @param idCardNo 老人身份证号
     * @param userId 当前上传人的用户编号
     * @return 发起评估时使用的报告相对路径
     */
    String upload(MultipartFile file, String idCardNo, Long userId);

    /**
     * 核对报告归属并评估脱敏正文，保存本次评分和护理建议。
     *
     * @param form 老人身份、体检机构和报告路径
     * @param userId 发起评估的用户编号，用于核对上传人
     * @param operator 写入评估记录的操作人登录名
     * @return 新增的健康评估记录编号
     */
    Long assess(HealthAssessmentDto form, Long userId, String operator);
}
