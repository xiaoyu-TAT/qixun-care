package com.zzyl.nursing.iot;

import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

/**
 * 报警发生时的设备与读数快照，以及接单、交接和办结信息。
 *
 * @author zzyl
 */
@Getter
@Setter
public class AlertRecord extends DeviceData
{
    /** 仅用于隔离上报超时的入住批次，不随收件记录返回。 */
    @com.fasterxml.jackson.annotation.JsonIgnore
    private Long reportCheckInId;
    private Long alertRuleId;
    private String alertRuleName;
    private String functionName;
    private String alertReason;
    private LocalDateTime periodAt;
    private Long elderId;
    private LocalDateTime claimedAt;
    private Boolean claimedByMe;
    private Boolean ownedByMe;
    private Boolean awaitingMe;
    private Boolean handoverPending;
    private Long dutyVersion;
    private Long handlingSeconds;
    private LocalDateTime followDueAt;
    private Boolean overdue;
    private Long processorId;
    private String processorName;
    private LocalDateTime processingTime;
    private String processingResult;
    private Integer type;
    private Integer status;
    private Integer revision;
}
