package com.zzyl.nursing.iot;

import java.util.ArrayList;
import java.util.List;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;

/**
 * 智能监测中的房间信息、床位列表和房间级设备。
 *
 * @author zzyl
 */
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
