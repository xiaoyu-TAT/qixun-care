package com.zzyl.nursing;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zzyl.common.constant.ScheduleConstants;
import com.zzyl.common.utils.JobMetrics;
import com.zzyl.nursing.cache.NursingLookupCache;
import com.zzyl.nursing.cache.NursingLookupCache.Region;
import com.zzyl.nursing.care.CarePlanner;
import com.zzyl.nursing.care.mapper.CareTaskMapper;
import com.zzyl.nursing.task.CareTaskJob;
import com.zzyl.quartz.domain.SysJob;
import com.zzyl.quartz.util.AbstractQuartzJob;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.quartz.JobDataMap;
import org.quartz.JobExecutionContext;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionSynchronizationUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OperationMetricsTest
{
    private final Logger logger = (Logger) LoggerFactory.getLogger("qixun.metrics");
    private final ListAppender<ILoggingEvent> events = new ListAppender<>();
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final NursingLookupCache cache = new NursingLookupCache(redis, new ObjectMapper());

    @BeforeEach
    void listen()
    {
        events.start();
        logger.addAppender(events);
    }

    @AfterEach
    void detach()
    {
        logger.detachAppender(events);
        events.stop();
    }

    private void expect(String... patterns)
    {
        assertEquals(patterns.length, events.list.size());
        for (int i = 0; i < patterns.length; i++)
        {
            ILoggingEvent event = events.list.get(i);
            assertEquals("INFO", event.getLevel().toString());
            assertNull(event.getThrowableProxy());
            assertTrue(event.getFormattedMessage().matches("QX_METRIC " + patterns[i]), event::getFormattedMessage);
        }
    }

    @Test
    void recordsOneOutcomePerReadWithoutNamesKeysOrPayloads()
    {
        @SuppressWarnings("unchecked")
        HashOperations<String, String, String> hash = mock(HashOperations.class);
        when(redis.<String, String>opsForHash()).thenReturn(hash);
        when(hash.get(anyString(), anyString())).thenReturn("[\"合成内容\"]", null, "损坏的合成内容")
            .thenThrow(new RedisConnectionFailureException("模拟连接详情"));
        assertEquals(List.of("合成内容"), cache.list(Region.LEVEL, String.class, List::of));
        assertNull(cache.room(921578L, () -> null));
        assertEquals(List.of(), cache.list(Region.PLAN, String.class, List::of));
        assertThrows(IllegalStateException.class, () -> cache.room(921578L, () -> {
            throw new IllegalStateException("模拟查询失败");
        }));
        expect("CACHE LEVEL HIT", "CACHE ROOM MISS", "CACHE PLAN INVALID", "CACHE ROOM READ_ERROR");
    }

    @Test
    void invalidationIsMeasuredOnlyAfterCommitAndBypassIsSeparate()
    {
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
        try
        {
            cache.list(Region.LEVEL, String.class, List::of);
            cache.invalidate(Region.PLAN);
            expect("CACHE LEVEL BYPASS");
            TransactionSynchronizationUtils.triggerAfterCommit();
        }
        finally
        {
            TransactionSynchronizationManager.clear();
        }
        when(redis.delete(List.of("zzyl:room:price"))).thenThrow(new RedisConnectionFailureException("模拟详情"));
        cache.invalidate(Region.ROOM);
        expect("CACHE LEVEL BYPASS", "CACHE PLAN CLEAR", "CACHE ROOM CLEAR_ERROR");
    }

    @Test
    void quartzReportsOneTimedOutcomeWithoutJobNameArgumentsOrException() throws Exception
    {
        runJob("careTaskJob.run()", () -> {});
        runJob("custom.work('合成参数')", () -> { throw new IllegalStateException("模拟异常"); });
        expect("JOB CARE OK [0-9]+ 0", "JOB OTHER FAILED [0-9]+ 0");
    }

    @Test
    void caughtPlannerFailureMarksTheQuartzRunAsPartial() throws Exception
    {
        CareTaskMapper tasks = mock(CareTaskMapper.class);
        CarePlanner planner = mock(CarePlanner.class);
        when(tasks.stays(any())).thenReturn(List.of(1L));
        when(planner.generate(eq(1L), any())).thenThrow(new IllegalStateException("模拟单条失败"));
        runJob("careTaskJob.run", new CareTaskJob(tasks, planner)::run);
        expect("JOB CARE PARTIAL [0-9]+ 1");
    }

    @Test
    void swallowedFailuresBelongToOneRunAndDoNotHideTerminalErrors() throws Exception
    {
        JobMetrics.itemFailed();
        runJob("careTaskJob.run", () -> {
            JobMetrics.itemFailed();
            JobMetrics.itemFailed();
        });
        runJob("alertDeliveryTask.dispatch", () -> {
            JobMetrics.itemFailed();
            throw new IllegalStateException("模拟任务中断");
        });
        runJob("iotAlertTask.evaluate", () -> {});
        expect("JOB CARE PARTIAL [0-9]+ 2", "JOB DELIVERY FAILED [0-9]+ 1", "JOB IOT OK [0-9]+ 0");
    }

    @Test
    @SuppressWarnings("unchecked")
    void failedFillDoesNotCountAsAnotherLookup()
    {
        HashOperations<String, String, String> hash = mock(HashOperations.class);
        when(redis.<String, String>opsForHash()).thenReturn(hash);
        when(redis.execute(any(RedisScript.class), anyList(), anyString(), anyString())).thenReturn("合成版本");
        when(redis.execute(any(RedisScript.class), anyList(), anyString(), anyString(), anyString()))
            .thenThrow(new RedisConnectionFailureException("模拟连接详情"));
        assertEquals(List.of("合成值"), cache.list(Region.PROJECT, String.class, () -> List.of("合成值")));
        expect("CACHE PROJECT MISS", "CACHE PROJECT WRITE_ERROR");
    }

    private void runJob(String target, Runnable action) throws Exception
    {
        SysJob job = new SysJob();
        job.setJobName("合成名称");
        job.setInvokeTarget(target);
        JobDataMap data = new JobDataMap();
        data.put(ScheduleConstants.TASK_PROPERTIES, job);
        JobExecutionContext context = mock(JobExecutionContext.class);
        when(context.getMergedJobDataMap()).thenReturn(data);
        new AbstractQuartzJob()
        {
            @Override
            protected void doExecute(JobExecutionContext ignored, SysJob task)
            {
                action.run();
            }

            @Override
            protected void after(JobExecutionContext ignored, SysJob task, Exception error)
            {
                // 隔离原有调度日志数据库。
            }

            @Override
            protected void before(JobExecutionContext ignored, SysJob task)
            {
            }
        }.execute(context);
    }
}
