package com.zzyl.nursing.task;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Spring Task 入门示例。合同调度只由若依 Quartz 管理。
 *
 * @author zzyl
 */
@Component
@EnableScheduling
@ConditionalOnProperty(name = "zzyl.demo.spring-task", havingValue = "true")
public class MyTask
{
    private static final Logger log = LoggerFactory.getLogger(MyTask.class);

    @Scheduled(cron = "0/5 * * * * ?")
    public void executeTask()
    {
        log.info("Spring Task 五秒演示");
    }
}
