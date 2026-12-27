package com.zzyl.nursing.archive.mapper;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import org.apache.ibatis.annotations.Param;

/** 只映射档案要展示的字段。编号使用字符串，避免浏览器丢失 BIGINT 精度。 */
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

    List<Stay> search(@Param("name") String name, @Param("scope") String scope);
    List<Stay> stays(@Param("id") Long id, @Param("scope") String scope);
    String stayState(@Param("id") Long id);
    Profile profile(@Param("id") Long id);
    Agreement contract(@Param("id") Long id);
    List<Change> changes(@Param("id") Long id);
    List<Task> care(@Param("id") Long id, @Param("user") Long user, @Param("manager") boolean manager,
                    @Param("now") LocalDateTime now);
    List<Transfer> transfers(@Param("id") Long id, @Param("user") Long user, @Param("manager") boolean manager,
                             @Param("now") LocalDateTime now);
    List<Alert> alerts(@Param("id") Long id, @Param("user") Long user, @Param("personal") boolean personal);
    List<Assessment> assessments(@Param("id") Long id);
    List<Order> orders(@Param("id") Long id, @Param("now") LocalDateTime now);
}
