package com.zzyl.nursing.iot;

import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

@Getter
@Setter
public class SmartBed
{
    private Long id;
    private String bedNumber;
    private Integer bedStatus;
    private Long elderId;
    private String ename;
    @com.fasterxml.jackson.annotation.JsonIgnore
    private LocalDateTime checkInTime;
    private List<SensorView> deviceVos = new ArrayList<>();
}
