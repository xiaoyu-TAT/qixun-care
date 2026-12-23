package com.zzyl.nursing.iot;

import java.util.ArrayList;
import java.util.List;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class SmartRoom
{
    private Long id;
    private Long floorId;
    private String floorName;
    private String code;
    private String typeName;
    private BigDecimal price;
    private List<SmartBed> bedVoList = new ArrayList<>();
    private List<SensorView> deviceVos = new ArrayList<>();
}
