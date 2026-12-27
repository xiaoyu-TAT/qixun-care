package com.zzyl.nursing.care;

import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * 护理工作台上的任务快照。家属端使用独立的查询投影。
 *
 * @author zzyl
 */
@Getter
@Setter
public class CareTask
{
    private Long id;
    private Long checkInId;
    private Long elderId;
    private Long planId;
    private String planName;
    private Long projectId;
    private String projectName;
    private LocalDateTime scheduledAt;
    private LocalDateTime dueAt;
    private Integer shiftNo;
    private Long assigneeId;
    private Long pendingToId;
    private Integer status;
    private LocalDateTime executedAt;
    private Long executorId;
    private String note;
    private Integer version;

    private String elderName;
    private String bedNumber;
    private String assigneeName;
    private String pendingName;
    private boolean mine;
    private boolean incoming;
    private boolean overdue;
}
