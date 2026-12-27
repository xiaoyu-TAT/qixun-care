package com.zzyl.nursing.care;

import com.zzyl.common.core.domain.AjaxResult;
import com.zzyl.common.exception.ServiceException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * 将护理执行与家属查询的权限、参数和业务异常转换为页面提示。
 *
 * @author zzyl
 */
@RestControllerAdvice(basePackageClasses = CareController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
@Slf4j
public class CareExceptionHandler
{
    @ExceptionHandler(AccessDeniedException.class)
    public AjaxResult denied()
    {
        return AjaxResult.error(403, "你没有执行该操作的权限，请联系管理员授权。");
    }

    @ExceptionHandler(ServiceException.class)
    public AjaxResult business(ServiceException error)
    {
        return AjaxResult.error(error.getCode() == null ? 500 : error.getCode(), error.getMessage());
    }

    @ExceptionHandler(BindException.class)
    public AjaxResult validation(BindException error)
    {
        var field = error.getFieldError();
        return field == null || field.isBindingFailure() ? input() : AjaxResult.error(field.getDefaultMessage());
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
        MissingServletRequestParameterException.class})
    public AjaxResult input()
    {
        return AjaxResult.error("提交的信息缺失或格式有误，请核对后重新提交。");
    }

    @ExceptionHandler(Exception.class)
    public AjaxResult system(Exception error)
    {
        log.error("S 护理执行服务异常，类型={}", error.getClass().getSimpleName());
        return AjaxResult.error("护理服务暂时不可用，请稍后重试。若问题持续，请联系管理员。");
    }
}
