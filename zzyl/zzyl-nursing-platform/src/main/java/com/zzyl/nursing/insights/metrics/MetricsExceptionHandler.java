package com.zzyl.nursing.insights.metrics;

import com.zzyl.common.core.domain.AjaxResult;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.insights.brief.CareBriefController;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * 区分照护分析的权限、输入和服务异常，避免向前端暴露内部报错。
 *
 * @author zzyl
 */
@RestControllerAdvice(assignableTypes = {InsightMetricsController.class, CareBriefController.class})
@Order(Ordered.HIGHEST_PRECEDENCE)
@Slf4j
public class MetricsExceptionHandler
{
    @ExceptionHandler(AccessDeniedException.class)
    public AjaxResult denied()
    {
        return AjaxResult.error(403, "你没有查看该统计的权限，请联系管理员授权。");
    }

    @ExceptionHandler(ServiceException.class)
    public AjaxResult business(ServiceException error)
    {
        return AjaxResult.error(error.getCode() == null ? 500 : error.getCode(), error.getMessage());
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public AjaxResult input()
    {
        return AjaxResult.error("查询参数有误，请重新选择长者和统计周期。");
    }

    @ExceptionHandler(Exception.class)
    public AjaxResult system(Exception error)
    {
        log.error("S 统计查询失败，异常类型={}", error.getClass().getSimpleName());
        return AjaxResult.error("统计服务暂时不可用，请稍后重试。若问题持续，请联系管理员。");
    }
}
