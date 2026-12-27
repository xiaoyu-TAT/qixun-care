package com.zzyl.nursing.booking;

import com.zzyl.common.constant.HttpStatus;
import com.zzyl.common.core.domain.AjaxResult;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.member.MemberContractController;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * 家属填写的姓名、电话等不得进入错误响应和系统日志。
 *
 * @author zzyl
 */
@RestControllerAdvice(basePackageClasses = BookingErrorHandler.class, assignableTypes = MemberContractController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
@Slf4j
public class BookingErrorHandler
{
    private ResponseEntity<AjaxResult> error(int code, String message)
    {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(AjaxResult.error(code, message));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<AjaxResult> forbidden()
    {
        return error(HttpStatus.FORBIDDEN, "你没有执行该操作的权限，请联系管理员授权。");
    }

    /**
     * 沿用原预约失败码，仅补充可供家属端识别的业务原因。
     *
     * @param error 预约时段或取消次数冲突
     * @return 含业务原因码的预约失败响应
     */
    @ExceptionHandler(ReservationService.ConflictException.class)
    public ResponseEntity<AjaxResult> conflict(ReservationService.ConflictException error)
    {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON)
            .body(AjaxResult.error(HttpStatus.ERROR, error.getMessage()).put("reason", error.reason));
    }

    @ExceptionHandler(ServiceException.class)
    public ResponseEntity<AjaxResult> business(ServiceException error)
    {
        return error(error.getCode() == null ? HttpStatus.ERROR : error.getCode(), error.getMessage());
    }

    @ExceptionHandler(BindException.class)
    public ResponseEntity<AjaxResult> validation(BindException ex)
    {
        FieldError error = ex.getFieldError();
        return error == null || error.isBindingFailure() ? input()
            : error(HttpStatus.BAD_REQUEST, error.getDefaultMessage());
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
        MissingServletRequestParameterException.class})
    public ResponseEntity<AjaxResult> input()
    {
        return error(HttpStatus.BAD_REQUEST, "提交的信息缺失或格式有误，请核对后重新提交。");
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<AjaxResult> system(Exception ex)
    {
        log.error("S 家属服务请求失败，异常类型={}", ex.getClass().getSimpleName());
        return error(HttpStatus.ERROR, "服务暂时不可用，请稍后重试。若问题持续，请联系管理员。");
    }
}
