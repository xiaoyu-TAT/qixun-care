package com.zzyl.nursing.care.mapper;

import com.zzyl.nursing.care.CareQuery;
import com.zzyl.nursing.care.CareTask;
import java.time.LocalDateTime;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import org.apache.ibatis.annotations.Param;

/**
 * 护理任务排期、分工、交接班与执行记录的数据访问接口。
 *
 * @author zzyl
 */
public interface CareTaskMapper
{
    @Getter
    @Setter
    class Stay
    {
        private Long elderId;
        private LocalDateTime startDate;
        private LocalDateTime effectiveFrom;
        private LocalDateTime effectiveUntil;
    }

    @Getter
    @Setter
    class Item
    {
        private Long planId;
        private String planName;
        private Long projectId;
        private String projectName;
        private int cycle;
        private int frequency;
        private String expression;
        private LocalDateTime changedAt;
    }

    /**
     * 合并当前入住和仍有待执行任务的入住，供排期时补排或清理。
     *
     * @param now 判断入住起止时间的排期时刻
     * @return 去重后的入住编号
     */
    List<Long> stays(@Param("now") LocalDateTime now);

    /**
     * 锁定入住记录，使同一次入住的排期和变更按序办理。
     *
     * @param id 入住编号
     * @return 锁定的入住编号，记录不存在时返回 {@code null}
     */
    Long lockStay(@Param("id") Long id);

    /**
     * 锁定并核对在住长者、占用床位及生效合同，计算可排期的时间范围。
     *
     * @param id 入住编号
     * @param now 核验入住和合同的时间
     * @return 长者及入住有效期，条件不满足时返回 {@code null}
     */
    Stay activeStay(@Param("id") Long id, @Param("now") LocalDateTime now);

    /**
     * 查询指定时间段内未生成过任务的启用项目，已完成和已作废的任务也计入排重。
     *
     * @param id 入住编号
     * @param start 计划执行时间下限，含该时刻
     * @param end 计划执行时间上限，不含该时刻
     * @return 待展开执行时点的计划明细
     */
    List<Item> unscheduled(@Param("id") Long id, @Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /**
     * 写入计划和项目快照并回填护理任务编号。
     *
     * @param task 含计划时点、超时时限和班次分工的新任务
     * @return 新增的任务条数
     */
    int insert(CareTask task);

    /**
     * 在任务作废前取消本次入住待执行任务的未确认交班。
     *
     * @param id 入住编号
     * @param now 交班取消时间
     * @return 取消的交班记录数
     */
    int stopTransfers(@Param("id") Long id, @Param("now") LocalDateTime now);

    /**
     * 作废本次入住的待执行任务，同时清空待接班人并递增版本。
     *
     * @param id 入住编号
     * @return 作废的任务条数
     */
    int voidOpen(@Param("id") Long id);

    @Getter
    @Setter
    class Nurse
    {
        private Long id;
        private String name;
        private boolean recommended;
    }

    @Getter
    @Setter
    class Duty
    {
        private int shiftNo;
        private Long userId;
        private Long operatorId;
    }

    /**
     * 查询具备护理执行权限的护理员，优先列出已负责该长者报警的人员。
     *
     * @param id 用于匹配长者的入住编号
     * @return 带有推荐标记的护理员列表
     */
    List<Nurse> nurses(@Param("id") Long id);

    /**
     * 根据原岗分工和当日轮班确定各班负责人，排除不具备执行资格的人员。
     *
     * @param id 入住编号
     * @param dayNo 任务日的星期序号，周一为 1，周日为 7
     * @return 可自动分配任务的班次、负责人及分工操作人
     */
    List<Duty> duties(@Param("id") Long id, @Param("dayNo") int dayNo);

    /**
     * 新增或更新本次入住指定班次的固定分工。
     *
     * @param id 入住编号
     * @param shift 班次编号
     * @param user 原岗负责人编号
     * @param operator 保存分工的主管编号
     * @param now 分工更新时间
     */
    void saveDuty(@Param("id") Long id, @Param("shift") int shift, @Param("user") Long user,
                  @Param("operator") Long operator, @Param("now") LocalDateTime now);

    /**
     * 记录任务分配或交班，护理员发起的交班留待接收人确认。
     *
     * @param task 护理任务编号
     * @param kind 流转类型，0 为主管分配或转派，1 为交班，2 为按班次自动分配
     * @param from 原负责人编号，首次分配时可为空
     * @param to 接收护理员编号
     * @param operator 发起交班或安排分工的人员编号
     * @param now 流转发生时间
     */
    void transfer(@Param("task") Long task, @Param("kind") int kind, @Param("from") Long from,
                  @Param("to") Long to, @Param("operator") Long operator, @Param("now") LocalDateTime now);

    /**
     * 通过任务定位并锁定所属入住，供操作任务前核对入住状态。
     *
     * @param id 护理任务编号
     * @return 锁定的入住编号，任务或入住不存在时返回 {@code null}
     */
    Long lockTaskStay(@Param("id") Long id);

    /**
     * 锁定护理任务，读取办理所需的状态、时间、责任人和版本。
     *
     * @param id 护理任务编号
     * @return 当前任务快照，任务不存在时返回 {@code null}
     */
    CareTask lockTask(@Param("id") Long id);

    /**
     * 锁定仍启用且具备任务查看和执行权限的护理员。
     *
     * @param user 待核验的护理员编号
     * @return 符合条件的护理员编号，否则返回 {@code null}
     */
    Long lockNurse(@Param("user") Long user);

    /**
     * 按版本更新待执行任务的负责人，清除待接班人并递增版本。
     *
     * @param task 携带当前版本的任务
     * @param nurse 新负责人编号
     * @return 更新的任务条数，状态或版本变化时为 0
     */
    int assign(@Param("task") CareTask task, @Param("nurse") Long nurse);

    /**
     * 取消指定任务尚未确认且未撤回的交班。
     *
     * @param id 护理任务编号
     * @param now 交班取消时间
     * @return 本次取消的交班条数
     */
    int cancelTransfer(@Param("id") Long id, @Param("now") LocalDateTime now);

    /**
     * 按负责人和版本写入执行结果，清除待接班人并递增任务版本。
     *
     * @param task 携带当前版本的待执行任务
     * @param user 实际执行的护理员编号
     * @param status 执行结果，1 为正常完成，2 为执行异常
     * @param note 仅供内部查看的执行备注
     * @param now 实际执行时间
     * @return 成功记录结果的任务条数
     */
    int execute(@Param("task") CareTask task, @Param("user") Long user, @Param("status") int status,
                @Param("note") String note, @Param("now") LocalDateTime now);

    /**
     * 为执行异常的护理任务写入提醒记录。
     *
     * @param id 护理任务编号
     * @param now 提醒创建时间
     */
    void exceptionReminder(@Param("id") Long id, @Param("now") LocalDateTime now);

    /**
     * 为本次入住已到超时时限且仍未执行的任务补写缺失的超时提醒。
     *
     * @param id 入住编号
     * @param now 检查超时并记录提醒的时间
     */
    void overdueReminders(@Param("id") Long id, @Param("now") LocalDateTime now);

    /**
     * 按当前人员的可见范围查询任务，优先展示待执行项。
     *
     * @param query 任务视图、日期、班次、状态及姓名筛选条件
     * @param user 当前登录人员编号
     * @param manager 是否具备护理管理权限
     * @param now 核对入住有效性和计算超时标记的时间
     * @return 包含本人负责、待接班和超时标记的任务列表
     */
    List<CareTask> list(@Param("query") CareQuery query, @Param("user") Long user,
                        @Param("manager") boolean manager, @Param("now") LocalDateTime now);

    @Getter
    @Setter
    class Transfer
    {
        private Long id;
        private int kind;
        private String fromName;
        private String toName;
        private String operatorName;
        private LocalDateTime createdAt;
        private LocalDateTime confirmedAt;
        private LocalDateTime cancelledAt;
    }

    /**
     * 按负责人和版本设置或撤回待接班人，保留原负责人。
     *
     * @param task 携带负责人及当前版本的待执行任务
     * @param user 待接班人编号，撤回时传入 {@code null}
     * @return 更新的任务条数
     */
    int pending(@Param("task") CareTask task, @Param("user") Long user);

    /**
     * 仅在交班申请仍有效且接收人匹配时写入确认时间。
     *
     * @param id 护理任务编号
     * @param user 确认接班的护理员编号
     * @param now 接班确认时间
     * @return 本次确认的交班条数
     */
    int confirmTransfer(@Param("id") Long id, @Param("user") Long user, @Param("now") LocalDateTime now);

    /**
     * 在任务可见范围内按记录编号倒序查询分配与交接班历史。
     *
     * @param id 护理任务编号
     * @param user 当前登录人员编号
     * @param manager 是否具备护理管理权限
     * @param now 核对当前入住有效性的时间
     * @return 包含确认及取消时间的任务流转记录
     */
    List<Transfer> history(@Param("id") Long id, @Param("user") Long user, @Param("manager") boolean manager,
                           @Param("now") LocalDateTime now);
}
