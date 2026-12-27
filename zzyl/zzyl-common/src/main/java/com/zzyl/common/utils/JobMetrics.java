package com.zzyl.common.utils;

import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 只记录任务类别、执行结果、耗时与失败项数，不采集调用参数。
 *
 * @author zzyl
 */
public final class JobMetrics
{
    private static final Logger METRICS = LoggerFactory.getLogger("qixun.metrics");
    private static final Map<String, String> JOBS = Map.of(
        "careTaskJob.run", "CARE",
        "contractTask.updateContractStatusTask", "CONTRACT",
        "iotAlertTask.evaluate", "IOT",
        "alertDeliveryTask.dispatch", "DELIVERY",
        "helloTask.myTask", "HEARTBEAT");
    private static final ThreadLocal<JobMetrics> CURRENT = new ThreadLocal<>();
    private int failures;

    private JobMetrics() {}

    @FunctionalInterface
    public interface Action
    {
        /**
         * 执行一次调度任务。
         *
         * @throws Exception 任务中断时向调度器传递的异常
         */
        void run() throws Exception;
    }

    /** 调度任务捕获单项异常并继续时调用。手工刷新等非 Quartz 路径不计入。 */
    public static void itemFailed()
    {
        JobMetrics current = CURRENT.get();
        if (current != null)
        {
            current.failures++;
        }
    }

    public static void measure(String target, Action action) throws Exception
    {
        String method = target == null ? "" : StringUtils.substringBefore(target, "(").trim();
        String job = JOBS.getOrDefault(method, "OTHER");
        JobMetrics parent = CURRENT.get();
        JobMetrics run = new JobMetrics();
        CURRENT.set(run);
        long start = System.nanoTime();
        String result = "FAILED";
        try
        {
            action.run();
            result = run.failures == 0 ? "OK" : "PARTIAL";
        }
        finally
        {
            long millis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
            if (parent == null)
            {
                CURRENT.remove();
            }
            else
            {
                CURRENT.set(parent);
            }
            METRICS.info("QX_METRIC JOB {} {} {} {}", job, result, millis, run.failures);
        }
    }
}
