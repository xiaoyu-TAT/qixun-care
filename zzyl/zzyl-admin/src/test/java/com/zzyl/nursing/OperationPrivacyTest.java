package com.zzyl.nursing;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.zzyl.common.annotation.Log;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.framework.aspectj.LogAspect;
import com.zzyl.framework.web.exception.GlobalExceptionHandler;
import com.zzyl.system.domain.SysOperLog;
import java.util.Map;
import org.aspectj.lang.JoinPoint;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OperationPrivacyTest
{
    @Log(title = "护理记录")
    void action() {}

    @Log(title = "普通操作", isSaveRequestData = false)
    void ordinary() {}

    @Test
    void nursingAuditPreservesActivityButDoesNotSaveEitherPayload() throws Exception
    {
        var point = mock(JoinPoint.class);
        when(point.getTarget()).thenReturn(this);
        var entry = new SysOperLog();
        new LogAspect().getControllerMethodDescription(point, getClass().getDeclaredMethod("action").getAnnotation(Log.class),
                entry, Map.of("data", "合成病历正文"));
        assertEquals("护理记录", entry.getTitle());
        assertNull(entry.getOperParam());
        assertNull(entry.getJsonResult());
    }

    @Test
    void ordinaryResponsesKeepStatusButExcludePrivateFields() throws Exception
    {
        var point = mock(JoinPoint.class);
        when(point.getTarget()).thenReturn(new Object());
        var entry = new SysOperLog();
        new LogAspect().getControllerMethodDescription(point, getClass().getDeclaredMethod("ordinary").getAnnotation(Log.class),
                entry, Map.of("code", 200, "data", Map.of("phone", "合成联系方式", "password", "合成口令",
                        "idCardNo", "合成证件", "token", "合成令牌")));
        assertTrue(entry.getJsonResult().contains("200"));
        assertFalse(entry.getJsonResult().contains("合成"));
    }

    @Test
    void uncaughtFailuresAndInvalidPathValuesAreNeverEchoedOrLogged()
    {
        Logger logger = (Logger) LoggerFactory.getLogger(GlobalExceptionHandler.class);
        var events = new ListAppender<ILoggingEvent>();
        events.start();
        logger.addAppender(events);
        try
        {
            String detail = "合成报告内容";
            var request = new MockHttpServletRequest("GET", "/test/" + detail);
            var handler = new GlobalExceptionHandler();
            var unknown = handler.handleRuntimeException(new IllegalStateException(detail), request);
            assertEquals(500, unknown.get("code"));
            assertFalse(unknown.toString().contains(detail));
            assertFalse(handler.handleException(new Exception(detail), request).toString().contains(detail));
            var invalid = new MethodArgumentTypeMismatchException(detail, Long.class, "id", null, null);
            assertFalse(handler.handleMethodArgumentTypeMismatchException(invalid, request).toString().contains(detail));
            assertEquals(403, handler.handleAccessDeniedException(new AccessDeniedException(detail), request).get("code"));
            var business = handler.handleServiceException(new ServiceException("名额已满，请选择其他时段。", 409), request);
            assertEquals(409, business.get("code"));
            assertEquals("名额已满，请选择其他时段。", business.get("msg"));
            assertFalse(events.list.isEmpty());
            for (var event : events.list)
            {
                assertFalse(event.getFormattedMessage().contains(detail));
                assertNull(event.getThrowableProxy());
            }
        }
        finally
        {
            logger.detachAppender(events);
            events.stop();
        }
    }
}
