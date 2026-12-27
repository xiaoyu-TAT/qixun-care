package com.zzyl.nursing.iot;

import lombok.Getter;
import lombok.Setter;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

/**
 * 设备可绑定的在住老人或设施位置，包含显示名称和层级路径。
 *
 * @author zzyl
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Binding
{
    /**
     * 与 DeviceMapper 中的接入层级一致，随身设备直接绑定在住老人。
     */
    static final int RESIDENT = -1;
    static final int FLOOR = 0;
    static final int ROOM = 1;
    static final int BED = 2;

    private Long id;
    private String label;
    private String path;
    private Integer physicalLocationType;
}
