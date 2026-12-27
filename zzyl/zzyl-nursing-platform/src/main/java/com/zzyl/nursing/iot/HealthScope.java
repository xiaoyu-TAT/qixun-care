package com.zzyl.nursing.iot;

import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

/**
 * 家属可查看的老人、设备绑定版本和读数起始时间。
 *
 * @author zzyl
 */
@Getter
@Setter
public class HealthScope
{
    private Long deviceId;
    private Integer bindingVersion;
    private Long elderId;
    private LocalDateTime since;
}
