package com.zzyl.nursing.care.mapper;

import com.zzyl.nursing.care.CareQuery;
import com.zzyl.nursing.care.CareTask;
import java.time.LocalDateTime;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import org.apache.ibatis.annotations.Param;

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

    List<Long> stays(@Param("now") LocalDateTime now);
    Long lockStay(@Param("id") Long id);
    Stay activeStay(@Param("id") Long id, @Param("now") LocalDateTime now);
    List<Item> plans(@Param("id") Long id);
    List<Long> scheduled(@Param("id") Long id, @Param("start") LocalDateTime start, @Param("end") LocalDateTime end);
    int insert(CareTask task);
    int stopTransfers(@Param("id") Long id, @Param("now") LocalDateTime now);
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

    List<Nurse> nurses(@Param("id") Long id);
    List<Duty> duties(@Param("id") Long id);
    void saveDuty(@Param("id") Long id, @Param("shift") int shift, @Param("user") Long user,
                  @Param("operator") Long operator, @Param("now") LocalDateTime now);
    void transfer(@Param("task") Long task, @Param("kind") int kind, @Param("from") Long from,
                  @Param("to") Long to, @Param("operator") Long operator, @Param("now") LocalDateTime now);

    Long lockTaskStay(@Param("id") Long id);
    CareTask lockTask(@Param("id") Long id);
    Long lockNurse(@Param("user") Long user);
    int assign(@Param("task") CareTask task, @Param("nurse") Long nurse);
    int cancelTransfer(@Param("id") Long id, @Param("now") LocalDateTime now);
    int execute(@Param("task") CareTask task, @Param("user") Long user, @Param("status") int status,
                @Param("note") String note, @Param("now") LocalDateTime now);
    void exceptionReminder(@Param("id") Long id, @Param("now") LocalDateTime now);
    void overdueReminders(@Param("id") Long id, @Param("now") LocalDateTime now);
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

    int pending(@Param("task") CareTask task, @Param("user") Long user);
    int confirmTransfer(@Param("id") Long id, @Param("user") Long user, @Param("now") LocalDateTime now);
    List<Transfer> history(@Param("id") Long id, @Param("user") Long user, @Param("manager") boolean manager,
                           @Param("now") LocalDateTime now);
}
