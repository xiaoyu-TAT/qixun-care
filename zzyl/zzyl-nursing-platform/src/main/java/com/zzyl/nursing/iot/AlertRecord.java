package com.zzyl.nursing.iot;

import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

@Getter
@Setter
public class AlertRecord extends DeviceData
{
    private Long alertRuleId;
    private String alertRuleName;
    private String functionName;
    private String alertReason;
    private LocalDateTime periodAt;
    private Long elderId;
    private Long processorId;
    private String processorName;
    private LocalDateTime processingTime;
    private String processingResult;
    private Integer type;
    private Integer status;
    private Integer revision;
}
