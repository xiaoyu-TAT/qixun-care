package com.zzyl.nursing.iot;

import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 接入设备的楼层及直接绑定在该楼层的设备。
 *
 * @author zzyl
 */
@Getter
@Setter
public class SmartFloor
{
    private Long id;
    private String name;
    private Integer code;
    private List<SensorView> deviceVos = new ArrayList<>();
}
