package com.zzyl.nursing.assistant.data.mapper;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Param;

/**
 * 只读取工作流需要的字段，证件号仅在数据库内用于关联。
 *
 * @author zzyl
 */
public interface AssistantDataMapper
{
    /**
     * 查询与本次入住和家属关系匹配、尚未过期的待探访预约。
     *
     * @param start 探访日期下界，含当天
     * @param end 探访日期上界，不含当天
     * @param limit 最多读取的预约条数，含判断是否还有记录所需的额外一条
     * @return 按到访时间和预约编号升序排列的长者姓名、到访时间及访客姓名
     */
    List<Map<String, Object>> visits(@Param("start") LocalDate start, @Param("end") LocalDate end,
                                     @Param("limit") int limit);

    /**
     * 按编号或完整姓名匹配在住长者，供助手区分同名人员。
     *
     * @param id 长者编号，提供时优先按编号匹配
     * @param name 未指定编号时用于精确匹配的长者姓名
     * @param limit 最多读取的候选人数
     * @return 按长者编号升序排列的候选人编号和姓名
     */
    List<Map<String, Object>> candidates(@Param("id") Long id, @Param("name") String name,
                                         @Param("limit") int limit);

    /**
     * 查询已确认身份的长者本次入住的基本信息。
     *
     * @param id 长者编号
     * @param today 用于计算周岁的院内日期
     * @return 基本资料、入住时间、房间和护理等级，无有效入住时返回 {@code null}
     */
    Map<String, Object> basic(@Param("id") Long id, @Param("today") LocalDate today);

    /**
     * 按证件和姓名关联在住长者的最新健康评估。
     *
     * @param id 长者编号
     * @return 长者姓名、评估时间、得分、风险等级和待脱敏的摘要，无匹配评估时返回 {@code null}
     */
    Map<String, Object> health(@Param("id") Long id);
}
