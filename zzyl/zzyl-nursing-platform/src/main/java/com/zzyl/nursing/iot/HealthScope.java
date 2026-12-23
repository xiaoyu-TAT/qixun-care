package com.zzyl.nursing.iot;

import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

@Getter
@Setter
public class HealthScope
{
    private Long deviceId;
    private Integer bindingVersion;
    private Long elderId;
    private LocalDateTime since;
}
