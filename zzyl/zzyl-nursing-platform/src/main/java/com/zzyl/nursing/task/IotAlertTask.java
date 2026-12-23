package com.zzyl.nursing.task;

import com.zzyl.nursing.iot.AlertEngine;
import com.zzyl.nursing.iot.IotTime;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component("iotAlertTask")
@RequiredArgsConstructor
public class IotAlertTask
{
    private final AlertEngine engine;

    public void evaluate()
    {
        LocalDateTime end = LocalDateTime.now(IotTime.ZONE).truncatedTo(ChronoUnit.MINUTES);
        engine.evaluate(end.minusMinutes(1));
    }
}
