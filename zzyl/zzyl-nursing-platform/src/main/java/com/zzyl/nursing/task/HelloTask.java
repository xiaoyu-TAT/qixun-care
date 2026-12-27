package com.zzyl.nursing.task;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 护理调度心跳任务，用于验证任务启停、手动执行和日志记录。
 *
 * @author zzyl
 */
@Component("helloTask")
public class HelloTask
{
    private static final Logger log = LoggerFactory.getLogger(HelloTask.class);

    public void myTask()
    {
        log.info("护理调度心跳正常");
    }
}
