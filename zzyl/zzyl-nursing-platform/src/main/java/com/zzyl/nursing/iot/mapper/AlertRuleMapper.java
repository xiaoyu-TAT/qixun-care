package com.zzyl.nursing.iot.mapper;

import com.zzyl.nursing.iot.AlertRule;
import com.zzyl.nursing.iot.CareAssignment;
import com.zzyl.nursing.iot.Receiver;
import java.util.List;
import org.apache.ibatis.annotations.Param;

/**
 * 维护报警规则及其版本，查询接收岗位并维护老人和护理员的对应关系。
 *
 * @author zzyl
 */
public interface AlertRuleMapper
{
    /**
     * 按可选条件筛选规则，优先显示设备当前名称。
     *
     * @param name 规则名称关键字
     * @param product 产品标识
     * @param function 指标名称关键字
     * @param status 启用状态，为空时不限状态
     * @return 按编号倒序排列的规则
     */
    List<AlertRule> list(@Param("name") String name, @Param("product") String product,
                         @Param("function") String function, @Param("status") Integer status);

    /**
     * 读取指定报警规则及其当前设备名称。
     *
     * @param id 规则编号
     * @return 报警规则，已删除时为空
     */
    AlertRule find(@Param("id") Long id);

    /**
     * 在报警判定前锁定规则，用于核对启用状态和版本。
     *
     * @param id 规则编号
     * @return 锁定后的规则，已删除时为空
     */
    AlertRule lock(@Param("id") Long id);

    /**
     * 写入规则的适用设备、指标、阈值和生效时段。
     *
     * @param rule 新增的规则，写入后回填规则编号
     */
    void insert(AlertRule rule);

    /**
     * 保存规则配置并递增版本，隔离旧版本的连续判定记录。
     *
     * @param rule 含规则编号和更新人的新配置
     * @return 实际更新的规则数
     */
    int update(AlertRule rule);

    /**
     * 仅在启用状态发生变化时更新规则并递增版本。
     *
     * @param id 规则编号
     * @param status 目标启用状态
     * @param user 操作人名称
     * @return 状态实际变更的规则数
     */
    int status(@Param("id") Long id, @Param("status") int status, @Param("user") String user);

    /**
     * 删除指定规则，保留已生成的历史报警。
     *
     * @param id 规则编号
     * @return 实际删除的规则数
     */
    int delete(@Param("id") Long id);

    /**
     * 筛选账号与指定岗位角色均有效的报警接收人。
     *
     * @param role 护理或维修岗位的角色标识
     * @return 去重后的员工编号和姓名
     */
    List<Receiver> staff(@Param("role") String role);

    /**
     * 查询在住老人及其负责护理员，包含尚未分配护理员的老人。
     *
     * @return 按老人汇总的床位和护理员分配信息
     */
    List<CareAssignment> assignments();

    /**
     * 分配护理员前锁定老人及其当前有效的入住记录。
     *
     * @param id 老人编号
     * @return 在住老人的编号，不符合入住条件时为空
     */
    Long lockResident(@Param("id") Long id);

    /**
     * 清除指定老人原有的负责护理员关系。
     *
     * @param id 老人编号
     */
    void clearNurses(@Param("id") Long id);

    /**
     * 批量写入指定老人的负责护理员关系。
     *
     * @param id 老人编号
     * @param nurses 已核实资格并去重的护理员编号
     */
    void addNurses(@Param("id") Long id, @Param("nurses") List<Long> nurses);
}
