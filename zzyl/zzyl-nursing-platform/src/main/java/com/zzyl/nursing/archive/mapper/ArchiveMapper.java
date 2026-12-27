package com.zzyl.nursing.archive.mapper;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import org.apache.ibatis.annotations.Param;

/**
 * 只映射档案要展示的字段。编号使用字符串，避免浏览器丢失 BIGINT 精度。
 *
 * @author zzyl
 */
public interface ArchiveMapper
{
    @Getter
    @Setter
    class Stay
    {
        private String checkInId;
        private String elderName;
        private String cardTail;
        private String bedNumber;
        private String nursingLevelName;
        private int status;
        private String stayState;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime startDate;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime endDate;
    }

    @Getter
    @Setter
    class Profile extends Stay
    {
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime createTime;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime feeStartDate;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime feeEndDate;
        @JsonFormat(shape = JsonFormat.Shape.STRING)
        private BigDecimal deposit;
        @JsonFormat(shape = JsonFormat.Shape.STRING)
        private BigDecimal bedFee;
        @JsonFormat(shape = JsonFormat.Shape.STRING)
        private BigDecimal nursingFee;
    }

    @Getter
    @Setter
    class Agreement
    {
        private String contractName;
        private String numberTail;
        private String phoneTail;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime signDate;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime startDate;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime endDate;
        private int status;
    }

    @Getter
    @Setter
    class Change
    {
        private int revision;
        private String actionType;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime changedAt;
        private String oldBedNumber;
        private String newBedNumber;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime oldContractUntil;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime newContractUntil;
    }

    @Getter
    @Setter
    class Task
    {
        private String id;
        private String projectName;
        private String planName;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime scheduledAt;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime executedAt;
        private int status;
        private String assignee;
        private String pendingTo;
    }

    @Getter
    @Setter
    class Transfer
    {
        private String id;
        private String taskId;
        private String projectName;
        private int kind;
        private String fromName;
        private String toName;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime createdAt;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime confirmedAt;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime cancelledAt;
    }

    @Getter
    @Setter
    class Alert
    {
        private String id;
        private String ruleName;
        private int status;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime createTime;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime claimedAt;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime processingTime;
        private String processor;
        private boolean resultRecorded;
        private boolean claimedByMe;
        private boolean ownedByMe;
        private boolean awaitingMe;
        private boolean handoverPending;
        private boolean overdue;
    }

    @Getter
    @Setter
    class Assessment
    {
        private String id;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime assessmentTime;
        private BigDecimal healthScore;
        private String riskLevel;
        private String nursingLevelName;
    }

    @Getter
    @Setter
    class Order
    {
        private String id;
        private String projectName;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime serviceTime;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime startedAt;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime abortedAt;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime completedAt;
        private int status;
        @JsonFormat(shape = JsonFormat.Shape.STRING)
        private BigDecimal amount;
        private String billId;
        @JsonFormat(shape = JsonFormat.Shape.STRING)
        private BigDecimal billAmount;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime confirmedAt;
    }

    /**
     * 按登记时的长者姓名和入住状态查找入住记录。
     *
     * @param name 登记姓名的片段，空值表示不限姓名
     * @param scope 入住状态范围，未指定时不限定状态
     * @return 包含登记姓名、床位及证件尾号的入住快照列表
     */
    List<Stay> search(@Param("name") String name, @Param("scope") String scope);

    /**
     * 以指定入住记录确定长者，查询该长者的历次入住。
     *
     * @param id 用于确定长者的入住编号
     * @param scope 需匹配的入住状态，未指定时查询全部状态
     * @return 按登记时间从新到旧排列的入住记录
     */
    List<Stay> stays(@Param("id") Long id, @Param("scope") String scope);

    /**
     * 结合长者、床位和合同信息判定入住状态。
     *
     * @param id 入住编号
     * @return 入住状态，记录不存在时返回 {@code null}
     */
    String stayState(@Param("id") Long id);

    /**
     * 读取本次入住的登记快照和计费配置。
     *
     * @param id 入住编号
     * @return 登记资料、费用和计费期限，入住不存在时返回 {@code null}
     */
    Profile profile(@Param("id") Long id);

    /**
     * 按入住编号和长者身份匹配合同，仅展示合同号与联系电话的尾号。
     *
     * @param id 入住编号
     * @return 合同概况，无匹配合同时返回 {@code null}
     */
    Agreement contract(@Param("id") Long id);

    /**
     * 查询本次入住的续签、换床和退住记录。
     *
     * @param id 入住编号
     * @return 按修订版本倒序排列的变更明细
     */
    List<Change> changes(@Param("id") Long id);

    /**
     * 按护理任务的可见范围查询本次入住的任务。
     *
     * @param id 入住编号
     * @param user 当前员工编号
     * @param manager 是否具备护理管理权限
     * @param now 用于核对入住和合同有效期的时刻
     * @return 当前员工可查看的任务及其分配情况
     */
    List<Task> care(@Param("id") Long id, @Param("user") Long user, @Param("manager") boolean manager,
                    @Param("now") LocalDateTime now);

    /**
     * 按所属任务的可见范围查询护理分配和交接历史。
     *
     * @param id 入住编号
     * @param user 当前员工编号
     * @param manager 是否具备护理管理权限
     * @param now 判断任务可见性的时刻
     * @return 当前员工可查看的分配及交接明细
     */
    List<Transfer> transfers(@Param("id") Long id, @Param("user") Long user, @Param("manager") boolean manager,
                             @Param("now") LocalDateTime now);

    /**
     * 只查询分发给当前员工的报警，区分入住报警和未关联入住的个人报警。
     *
     * @param id 确定本次入住和长者的入住编号
     * @param user 报警收件员工编号
     * @param personal 为真时查询未关联入住的个人报警，否则查询本次入住报警
     * @return 报警及其接单、交接和处置进度
     */
    List<Alert> alerts(@Param("id") Long id, @Param("user") Long user, @Param("personal") boolean personal);

    /**
     * 按入住登记的完整证件号码精确匹配个人健康评估。
     *
     * @param id 提供证件信息的入住编号
     * @return 同证件下的个人评估概览，不限于本次入住期间
     */
    List<Assessment> assessments(@Param("id") Long id);

    /**
     * 按当前家属授权筛选本次入住的护理订单。
     *
     * @param id 入住编号
     * @param now 用于核验家属绑定、入住和合同有效性的时刻
     * @return 仍获授权的订单及已完成订单的账单概况
     */
    List<Order> orders(@Param("id") Long id, @Param("now") LocalDateTime now);
}
