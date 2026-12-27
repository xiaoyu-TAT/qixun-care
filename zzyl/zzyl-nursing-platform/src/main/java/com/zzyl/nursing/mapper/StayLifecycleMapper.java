package com.zzyl.nursing.mapper;

import com.zzyl.nursing.dto.AbstractStayChange;
import com.zzyl.nursing.vo.StayTimeline;
import com.zzyl.nursing.vo.StayTimeline.Change;
import com.zzyl.nursing.vo.StayTimeline.Pending;
import java.util.List;
import org.apache.ibatis.annotations.Param;

/**
 * 入住续签、换床、退住时的状态核验、变更留档及关联资料更新。
 *
 * @author zzyl
 */
public interface StayLifecycleMapper
{
    /**
     * 联查入住、床位、计费配置和合同，计算当前入住状态。
     *
     * @param id 入住编号
     * @param lock 是否在办理变更时锁定查询记录
     * @return 入住现状及合同期限，记录或关联配置缺失时返回 {@code null}
     */
    StayTimeline current(@Param("id") Long id, @Param("lock") boolean lock);

    /**
     * 读取本次入住最后一次变更的版本号。
     *
     * @param id 入住编号
     * @param lock 是否锁定最新变更记录
     * @return 最新版本号，尚无变更记录时返回 {@code null}
     */
    Integer revision(@Param("id") Long id, @Param("lock") boolean lock);

    /**
     * 按版本倒序查询续签、换床和退住历史。
     *
     * @param id 入住编号
     * @return 包含办理人、时间及变更前后信息的历史记录
     */
    List<Change> changes(Long id);

    /**
     * 核对退住时需要作废的待执行护理任务。
     *
     * @param id 入住编号
     * @param lock 是否锁定待执行任务
     * @return 按任务编号排列的待办及任务版本
     */
    List<Pending> tasks(@Param("id") Long id, @Param("lock") boolean lock);

    /**
     * 核对本次入住仍待服务或服务中的护理订单。
     *
     * @param id 入住编号
     * @param lock 是否锁定未结订单
     * @return 未结订单及其预约服务时间
     */
    List<Pending> orders(@Param("id") Long id, @Param("lock") boolean lock);

    /**
     * 核对本次入住的待接单及处理中报警，兼顾未登记入住编号的长者报警。
     *
     * @param stay 含入住编号、长者编号和入住起始时间的当前记录
     * @param lock 是否锁定未结报警
     * @return 按报警编号排列的未结报警及发生时间
     */
    List<Pending> alerts(@Param("stay") StayTimeline stay, @Param("lock") boolean lock);

    /**
     * 从未退住记录及关联合同、计费配置复制原始数据，保存本次变更快照。
     *
     * @param id 入住编号
     * @param bed 换床时的新床位主键，其他变更传入 {@code null}
     * @param change 变更版本、操作信息、新值及作废任务数
     * @return 写入的变更记录数
     */
    int archive(@Param("id") Long id, @Param("bed") Long bed, @Param("change") Change change);

    /**
     * 续签尚未终止的合同，过期续签时重新确定合同起始时间。
     *
     * @param id 入住编号
     * @param form 新合同名称、协议路径和签约时间
     * @param change 新合同编号、截止时间及办理信息
     * @return 成功延长有效期的合同数
     */
    int renew(@Param("id") Long id, @Param("form") AbstractStayChange.Renew form, @Param("change") Change change);

    /**
     * 将未退住记录的入住截止时间同步至续签合同的截止时间。
     *
     * @param id 入住编号
     * @param change 包含续签截止时间和办理信息的变更记录
     * @return 延长入住期限的记录数
     */
    int extendStay(@Param("id") Long id, @Param("change") Change change);

    /**
     * 换床时更新床位费，续签时更新计费截止日期。
     *
     * @param id 入住编号
     * @param change 包含变更类型、新床位费或合同截止时间的变更记录
     * @return 更新的计费配置条数
     */
    int updateFees(@Param("id") Long id, @Param("change") Change change);

    /**
     * 将未退住记录的床位主键和床位编号更新为目标床位。
     *
     * @param id 入住编号
     * @param bed 已占用的目标床位主键
     * @param change 含新床位编号及办理信息的变更记录
     * @return 完成床位变更的入住记录数
     */
    int move(@Param("id") Long id, @Param("bed") Long bed, @Param("change") Change change);

    /**
     * 将仍在住的登记记录标记为已退住。
     *
     * @param id 入住编号
     * @param change 含退住办理人及办理时间的变更记录
     * @return 本次关闭的入住记录数
     */
    int close(@Param("id") Long id, @Param("change") Change change);

    /**
     * 办理合同终止，保留已终止合同原有的终止日期和提交人。
     *
     * @param id 入住编号
     * @param change 含退住办理人及办理时间的变更记录
     * @return 本次终止的合同数
     */
    int terminate(@Param("id") Long id, @Param("change") Change change);

    /**
     * 核对长者仍在原床位后，更新长者主档中的床位和在住状态。
     *
     * @param stay 包含长者编号和原床位主键的入住记录
     * @param bed 换床时的新床位主键，退住时传入 {@code null}
     * @param change 含新床位编号及办理信息的变更记录
     * @return 更新的长者档案数，原床位或状态不符时为 0
     */
    int relocate(@Param("stay") StayTimeline stay, @Param("bed") Long bed, @Param("change") Change change);

    /**
     * 换床或退住后，将仍处于占用状态的原床位恢复为空闲。
     *
     * @param bed 原床位主键
     * @param operator 办理换床或退住的操作人
     * @return 本次释放的床位数
     */
    int release(@Param("bed") Long bed, @Param("operator") String operator);
}
