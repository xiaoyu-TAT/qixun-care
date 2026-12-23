package com.zzyl.nursing.iot;

import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class SmartFloor
{
    private Long id;
    private String name;
    private Integer code;
    private List<SensorView> deviceVos = new ArrayList<>();
}
