package com.zzyl.nursing.task;

import com.zzyl.nursing.iot.AlertEngine;
import com.zzyl.nursing.iot.IotTime;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component("iotAlertTask")
@RequiredArgsConstructor
public class IotAlertTask
{
    private final AlertEngine engine;

    @Value("${ZZYL_IOT_REPORT_TIMEOUT_MINUTES:15}")
    private int timeoutMinutes;

    public void evaluate()
    {
        Clock clock = Clock.system(IotTime.ZONE);
        LocalDateTime end = LocalDateTime.now(clock).truncatedTo(ChronoUnit.MINUTES);
        engine.evaluate(end.minusMinutes(1));
        engine.checkReports(clock, timeoutMinutes);
    }
}
