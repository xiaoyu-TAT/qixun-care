package com.zzyl.nursing.iot;

import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

@Getter
@Setter
public class AlertQuery
{
    private Long id;
    private Boolean mine;
    private Boolean awaitingMe;
    private Boolean overdue;
    private Long seriesOf;
    private String deviceName;
    private Integer status;
    private Integer type;
    @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime startTime;
    @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime endTime;
}
