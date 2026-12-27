package com.zzyl.nursing.iot;

import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

/**
 * 智能床位的入住信息和关联设备，按入住及换床时间确定读数起点。
 *
 * @author zzyl
 */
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
    @com.fasterxml.jackson.annotation.JsonIgnore
    private LocalDateTime lastMoveTime;
    private List<SensorView> deviceVos = new ArrayList<>();

    public LocalDateTime readingsFrom(boolean wearable)
    {
        // 随身手表跟随同一位长者，固定传感器只保留这次占床后的读数。
        if (wearable || lastMoveTime == null)
        {
            return checkInTime;
        }
        return checkInTime == null || lastMoveTime.isAfter(checkInTime) ? lastMoveTime : checkInTime;
    }
}
