package com.zzyl.nursing.task;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** 在定时任务管理页中练习启停、立即执行和调度日志。 */
@Component("helloTask")
public class HelloTask
{
    private static final Logger log = LoggerFactory.getLogger(HelloTask.class);

    public void myTask()
    {
        log.info("HelloTask 演示任务执行成功");
    }
}
