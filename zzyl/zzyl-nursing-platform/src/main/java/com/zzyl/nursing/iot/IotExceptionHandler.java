package com.zzyl.nursing.iot;

import com.zzyl.common.core.domain.AjaxResult;
import com.zzyl.common.exception.ServiceException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * 统一处理智能监测接口的权限、输入、业务和系统异常。
 *
 * @author zzyl
 */
@RestControllerAdvice(basePackageClasses = DeviceController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
@Slf4j
public class IotExceptionHandler
{
    @ExceptionHandler(AccessDeniedException.class)
    public AjaxResult forbidden()
    {
        return AjaxResult.error(403, "你没有执行该操作的权限，请联系管理员授权。");
    }

    @ExceptionHandler(ServiceException.class)
    public AjaxResult business(ServiceException ex)
    {
        return AjaxResult.error(ex.getCode() == null ? 500 : ex.getCode(), ex.getMessage());
    }

    @ExceptionHandler(BindException.class)
    public AjaxResult validation(BindException ex)
    {
        FieldError error = ex.getFieldError();
        if (error == null || error.isBindingFailure())
        {
            return input();
        }
        return AjaxResult.error(error.getDefaultMessage());
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class})
    public AjaxResult input()
    {
        return AjaxResult.error("提交的信息缺失或格式有误，请核对后重新提交。");
    }

    @ExceptionHandler(Exception.class)
    public AjaxResult system(Exception ex)
    {
        log.error("S 智能监测请求处理失败，异常类型={}", ex.getClass().getSimpleName());
        return AjaxResult.error("智能监测服务暂时不可用，请稍后重试。若问题持续，请联系管理员。");
    }
}
