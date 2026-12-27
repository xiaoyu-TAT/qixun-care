package com.zzyl.web;

import com.zzyl.common.constant.Constants;
import com.zzyl.common.constant.ScheduleConstants;
import com.zzyl.common.utils.poi.ExcelUtil;
import com.zzyl.common.utils.spring.SpringUtils;
import com.zzyl.quartz.domain.SysJob;
import com.zzyl.quartz.domain.SysJobLog;
import com.zzyl.quartz.mapper.SysJobLogMapper;
import com.zzyl.quartz.service.ISysJobLogService;
import com.zzyl.quartz.service.impl.SysJobLogServiceImpl;
import com.zzyl.quartz.util.AbstractQuartzJob;
import com.zzyl.system.domain.SysLogininfor;
import com.zzyl.system.domain.SysOperLog;
import com.zzyl.system.mapper.SysLogininforMapper;
import com.zzyl.system.mapper.SysOperLogMapper;
import com.zzyl.system.service.impl.SysLogininforServiceImpl;
import com.zzyl.system.service.impl.SysOperLogServiceImpl;
import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Locale;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.quartz.JobDataMap;
import org.quartz.JobExecutionContext;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MonitorErrorMessageTest
{
    private static final String RAW = "合成异常原文";
    private static final String JOB_FAILED = "任务执行失败，请联系管理员核对任务配置和服务状态。";

    @Test
    void failedJobStoresOnlyActionableMessage() throws Exception
    {
        var store = mock(ISysJobLogService.class);
        var beans = new DefaultListableBeanFactory();
        beans.registerSingleton("jobLogService", store);
        var original = ReflectionTestUtils.getField(SpringUtils.class, "beanFactory");
        var context = mock(JobExecutionContext.class);
        var data = new JobDataMap();
        data.put(ScheduleConstants.TASK_PROPERTIES, new SysJob());
        when(context.getMergedJobDataMap()).thenReturn(data);
        try
        {
            new SpringUtils().postProcessBeanFactory(beans);
            new AbstractQuartzJob()
            {
                @Override
                protected void doExecute(JobExecutionContext context, SysJob job)
                {
                    throw new IllegalStateException(RAW);
                }
            }.execute(context);
        }
        finally
        {
            ReflectionTestUtils.setField(SpringUtils.class, "beanFactory", original);
        }
        var record = ArgumentCaptor.forClass(SysJobLog.class);
        verify(store).addJobLog(record.capture());
        assertEquals(Constants.FAIL, record.getValue().getStatus());
        assertEquals(JOB_FAILED, record.getValue().getExceptionInfo());
    }

    @Test
    void historicalJobStackDoesNotReachDetailListOrSpreadsheet() throws Exception
    {
        var mapper = mock(SysJobLogMapper.class);
        var service = new SysJobLogServiceImpl();
        ReflectionTestUtils.setField(service, "jobLogMapper", mapper);
        var query = new SysJobLog();
        var rows = List.of(failedJob(), new SysJobLog());
        when(mapper.selectJobLogList(query)).thenReturn(rows);
        when(mapper.selectJobLogById(1L)).thenReturn(failedJob());
        assertEquals(JOB_FAILED, service.selectJobLogById(1L).getExceptionInfo());
        assertNull(service.selectJobLogById(2L));
        assertSame(rows, service.selectJobLogList(query));
        assertEquals(JOB_FAILED, rows.get(0).getExceptionInfo());
        assertNull(rows.get(1).getExceptionInfo());
        checkExport(SysJobLog.class, rows);
    }

    private SysJobLog failedJob()
    {
        var job = new SysJobLog();
        job.setStatus(Constants.FAIL);
        job.setExceptionInfo("java.lang.IllegalStateException: " + RAW);
        return job;
    }

    @Test
    void loginLogAcceptsGroupedMinutesFromMessageTemplateOnly() throws Exception
    {
        var messages = new ResourceBundleMessageSource();
        messages.setBasename("i18n/messages");
        messages.setDefaultEncoding("UTF-8");
        String lock = messages.getMessage("user.password.retry.limit.exceed", new Object[] {5, 1440}, Locale.CHINA);
        assertTrue(lock.contains("1,440"));
        var mapper = mock(SysLogininforMapper.class);
        var service = new SysLogininforServiceImpl();
        ReflectionTestUtils.setField(service, "logininforMapper", mapper);
        var query = new SysLogininfor();
        var rows = List.of(login(lock), login(lock + RAW), login(lock.replace("1,440", "14,40")));
        when(mapper.selectLogininforList(query)).thenReturn(rows);

        assertSame(rows, service.selectLogininforList(query));
        assertEquals(lock, rows.get(0).getMsg());
        assertEquals("登录失败，请联系管理员核对登录记录。", rows.get(1).getMsg());
        assertEquals(rows.get(1).getMsg(), rows.get(2).getMsg());
        checkExport(SysLogininfor.class, rows);
    }

    @Test
    void loginListKeepsKnownReasonsAndReplacesLegacyDependencyErrors() throws Exception
    {
        var mapper = mock(SysLogininforMapper.class);
        var service = new SysLogininforServiceImpl();
        ReflectionTestUtils.setField(service, "logininforMapper", mapper);
        var query = new SysLogininfor();
        String lock = "密码输入错误5次，帐户锁定10分钟";
        var rows = List.of(login(RAW), login("验证码错误"), login(lock), login(lock + RAW), login(null));
        when(mapper.selectLogininforList(query)).thenReturn(rows);
        assertSame(rows, service.selectLogininforList(query));
        assertEquals("登录失败，请联系管理员核对登录记录。", rows.get(0).getMsg());
        assertEquals("验证码错误", rows.get(1).getMsg());
        assertEquals(lock, rows.get(2).getMsg());
        assertEquals(rows.get(0).getMsg(), rows.get(3).getMsg());
        checkExport(SysLogininfor.class, rows);
    }

    private SysLogininfor login(String reason)
    {
        var login = new SysLogininfor();
        login.setStatus(Constants.FAIL);
        login.setMsg(reason);
        return login;
    }

    @Test
    void historicalOperationFailureIsHiddenOnListAndDetail() throws Exception
    {
        var mapper = mock(SysOperLogMapper.class);
        var service = new SysOperLogServiceImpl();
        ReflectionTestUtils.setField(service, "operLogMapper", mapper);
        var query = new SysOperLog();
        var rows = List.of(failedOperation(), new SysOperLog());
        when(mapper.selectOperLogList(query)).thenReturn(rows);
        when(mapper.selectOperLogById(1L)).thenReturn(failedOperation());
        assertFalse(service.selectOperLogById(1L).getErrorMsg().contains(RAW));
        assertNull(service.selectOperLogById(2L));
        assertSame(rows, service.selectOperLogList(query));
        assertFalse(rows.get(0).getErrorMsg().contains(RAW));
        assertNull(rows.get(1).getErrorMsg());
        checkExport(SysOperLog.class, rows);
    }

    private SysOperLog failedOperation()
    {
        var log = new SysOperLog();
        log.setStatus(1);
        log.setErrorMsg(RAW);
        return log;
    }

    private <T> void checkExport(Class<T> type, List<T> rows) throws Exception
    {
        var response = new MockHttpServletResponse();
        new ExcelUtil<>(type).exportExcel(response, rows, "记录");
        try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(response.getContentAsByteArray())))
        {
            var sheet = workbook.getSheetAt(0);
            assertEquals(rows.size(), sheet.getLastRowNum());
            sheet.forEach(row -> row.forEach(cell -> assertFalse(cell.toString().contains(RAW))));
        }
    }
}
