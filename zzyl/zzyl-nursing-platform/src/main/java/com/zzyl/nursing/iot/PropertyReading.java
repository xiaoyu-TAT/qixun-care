package com.zzyl.nursing.iot;

import lombok.Getter;
import lombok.Setter;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;
import java.time.LocalDateTime;

/**
 * 设备某项服务属性的值和上报时间。
 *
 * @author zzyl
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class PropertyReading
{
    private String serviceId;
    private String functionId;
    private String value;
    private LocalDateTime eventTime;
}
