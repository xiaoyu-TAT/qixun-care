package com.zzyl.nursing.assistant.data.mapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Param;

/**
 * 查询护理助手可展示的任务、报警和合同明细。
 *
 * @author zzyl
 */
public interface AssistantWorkMapper
{
    /**
     * 按计划时间查询本次入住的护理任务，护理员仅可查看本人负责或待本人接收的任务。
     *
     * @param user 当前员工编号
     * @param manager 是否具备查看全员任务的管理权限
     * @param elder 长者编号，传入 {@code null} 时不限定长者
     * @param now 核验入住和合同有效性的时刻
     * @param start 计划时间起点，含该时刻
     * @param end 计划时间终点，不含该时刻
     * @param limit 最多读取的任务条数
     * @return 按计划时间和任务编号升序排列的可见任务
     */
    List<Map<String, Object>> tasks(@Param("user") long user, @Param("manager") boolean manager,
        @Param("elder") Long elder, @Param("now") LocalDateTime now, @Param("start") LocalDateTime start,
        @Param("end") LocalDateTime end, @Param("limit") int limit);

    /**
     * 查询指定员工收到的待处理或处理中的报警。
     *
     * @param user 报警接收人编号
     * @param elder 长者编号，传入 {@code null} 时不限定长者
     * @param limit 最多读取的报警条数
     * @return 按创建时间和报警编号倒序排列的未完成报警
     */
    List<Map<String, Object>> alerts(@Param("user") long user, @Param("elder") Long elder, @Param("limit") int limit);

    /**
     * 查询当前有效且在指定时段内到期的在住合同。
     *
     * @param elder 长者编号，传入 {@code null} 时不限定长者
     * @param now 到期时间起点，含该时刻，同时用于核验入住状态
     * @param end 到期时间终点，不含该时刻
     * @param limit 最多读取的合同条数
     * @return 按到期时间和合同编号升序排列的临期合同
     */
    List<Map<String, Object>> contracts(@Param("elder") Long elder, @Param("now") LocalDateTime now,
        @Param("end") LocalDateTime end, @Param("limit") int limit);
}
