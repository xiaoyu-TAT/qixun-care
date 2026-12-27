package com.zzyl.nursing.iot.mapper;

import com.zzyl.nursing.iot.*;
import com.zzyl.nursing.vo.MemberContractVo;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.session.ResultHandler;

/**
 * 依据家属与本次入住的有效关联，查询手表读数、健康趋势及报警。
 *
 * @author zzyl
 */
public interface MemberHealthMapper
{
    /**
     * 核实家属手机号、入住合同及老人身份后，建立与本次入住的关联。
     *
     * @param member 登录家属的会员编号
     * @param form 待核验的老人信息和绑定备注
     * @return 实际建立的关联数
     */
    int bind(@Param("member") Long member, @Param("form") FamilyBinding form);

    /**
     * 只解除当前家属本人名下的入住关联。
     *
     * @param member 登录家属的会员编号
     * @param id 家属与入住记录的关联编号
     * @return 实际解除的关联数
     */
    int unbind(@Param("member") Long member, @Param("id") Long id);

    /**
     * 重新核对合同和入住有效性，查询家属关联的老人及其手表。
     *
     * @param member 登录家属的会员编号
     * @return 当前仍有访问权的老人列表，未关联手表时设备信息为空
     */
    List<MemberElder> family(@Param("member") Long member);

    /**
     * 仅查询本人绑定的有效入住合同，不依赖手表或房型信息。
     *
     * @param member 登录家属的会员编号
     * @param handler 按签约时间和合同主键倒序逐条处理脱敏摘要
     */
    void contracts(@Param("member") Long member, ResultHandler<MemberContractVo> handler);

    /**
     * 校验家属与设备所属老人的本次入住关系，确定可访问的读数范围。
     *
     * @param member 登录家属的会员编号
     * @param iotId 手表的平台设备标识
     * @return 允许访问的设备、绑定版本和起始时间，未获授权时为空
     */
    HealthScope scope(@Param("member") Long member, @Param("iotId") String iotId);

    /**
     * 在当前授权和绑定范围内查询手表每个指标的最新读数。
     *
     * @param scope 已核实的设备访问范围
     * @return 按指标标识排列的最新读数
     */
    List<PropertyReading> properties(@Param("scope") HealthScope scope);

    /**
     * 按日或小时汇总手表的有效数值读数，未上报的时段不补零。
     *
     * @param scope 已核实的设备访问范围
     * @param function 手表指标标识
     * @param from 统计起点，包含该时刻
     * @param to 统计终点，不含该时刻
     * @param week 为真时按相对天数汇总，为假时按小时汇总
     * @return 各有效时段的平均读数
     */
    List<HealthPoint> statistics(@Param("scope") HealthScope scope, @Param("function") String function,
        @Param("from") LocalDateTime from, @Param("to") LocalDateTime to, @Param("week") boolean week);

    /**
     * 在授权范围内查询指定老人和指标的异常报警。
     *
     * @param scope 已核实的老人和设备访问范围
     * @param function 触发异常的指标标识
     * @param from 报警时间起点，包含该时刻
     * @param to 报警时间终点，不含该时刻
     * @return 按报警时间倒序排列的读数、原因和创建时间
     */
    List<AlertRecord> alerts(@Param("scope") HealthScope scope, @Param("function") String function,
        @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);
}
