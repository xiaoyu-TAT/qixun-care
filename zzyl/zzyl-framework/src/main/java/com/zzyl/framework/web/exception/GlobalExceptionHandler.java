package com.zzyl.framework.web.exception;

import javax.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BindException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingPathVariableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import com.zzyl.common.constant.HttpStatus;
import com.zzyl.common.core.domain.AjaxResult;
import com.zzyl.common.exception.DemoModeException;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.common.exception.user.BlackListException;
import com.zzyl.common.exception.user.CaptchaException;
import com.zzyl.common.exception.user.CaptchaExpireException;
import com.zzyl.common.exception.user.UserNotExistsException;
import com.zzyl.common.exception.user.UserPasswordNotMatchException;
import com.zzyl.common.utils.StringUtils;

/**
 * 全局异常处理器
 * 
 * @author ruoyi
 */
@RestControllerAdvice
public class GlobalExceptionHandler
{
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private static final String UNAVAILABLE = "服务暂时不可用，请稍后重试。若问题持续，请联系管理员。";
    private static final String INVALID = "请检查填写内容和格式后重新提交。";

    /**
     * 权限校验异常
     */
    @ExceptionHandler(AccessDeniedException.class)
    public AjaxResult handleAccessDeniedException(AccessDeniedException e, HttpServletRequest request)
    {
        log.warn("P 权限校验失败，异常类型={}", e.getClass().getSimpleName());
        return AjaxResult.error(HttpStatus.FORBIDDEN, "没有权限，请联系管理员授权");
    }

    /**
     * 请求方式不支持
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public AjaxResult handleHttpRequestMethodNotSupported(HttpRequestMethodNotSupportedException e,
            HttpServletRequest request)
    {
        log.warn("U 请求方式不匹配");
        return AjaxResult.error("当前请求方式不受支持，请刷新页面后重试。");
    }

    /**
     * 业务异常
     */
    @ExceptionHandler(ServiceException.class)
    public AjaxResult handleServiceException(ServiceException e, HttpServletRequest request)
    {
        Integer code = e.getCode();
        log.warn("业务请求未完成，返回码={}", code == null ? HttpStatus.ERROR : code);
        return StringUtils.isNotNull(code) ? AjaxResult.error(code, e.getMessage()) : AjaxResult.error(e.getMessage());
    }

    /**
     * 请求路径中缺少必需的路径变量
     */
    @ExceptionHandler(MissingPathVariableException.class)
    public AjaxResult handleMissingPathVariableException(MissingPathVariableException e, HttpServletRequest request)
    {
        log.warn("U 缺少请求参数");
        return AjaxResult.error("请求信息不完整，请返回列表重新选择。");
    }

    /**
     * 请求参数类型不匹配
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public AjaxResult handleMethodArgumentTypeMismatchException(MethodArgumentTypeMismatchException e, HttpServletRequest request)
    {
        log.warn("U 请求参数类型不匹配");
        return AjaxResult.error(INVALID);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public AjaxResult handleUploadLimit()
    {
        return AjaxResult.error("上传内容过大，请压缩文件或分批上传。");
    }

    /** 验证码和账号校验只按已知异常类型给出操作提示。 */
    @ExceptionHandler(CaptchaException.class)
    public AjaxResult handleInvalidCaptcha()
    {
        return AjaxResult.error("验证码错误，请重新输入。").put("captchaEnabled", true);
    }

    @ExceptionHandler(CaptchaExpireException.class)
    public AjaxResult handleExpiredCaptcha()
    {
        return AjaxResult.error("验证码已失效，请刷新验证码后重试。").put("captchaEnabled", true);
    }

    @ExceptionHandler({UserNotExistsException.class, UserPasswordNotMatchException.class})
    public AjaxResult handleInvalidCredentials()
    {
        return AjaxResult.error("账号或密码错误，请核对后重试。");
    }

    @ExceptionHandler(BlackListException.class)
    public AjaxResult handleLoginBlocked()
    {
        return AjaxResult.error("当前网络无法登录，请联系管理员。");
    }

    /**
     * 拦截未知的运行时异常
     */
    @ExceptionHandler(RuntimeException.class)
    public AjaxResult handleRuntimeException(RuntimeException e, HttpServletRequest request)
    {
        log.error("S 请求处理失败，异常类型={}", e.getClass().getSimpleName());
        return AjaxResult.error(UNAVAILABLE);
    }

    /**
     * 系统异常
     */
    @ExceptionHandler(Exception.class)
    public AjaxResult handleException(Exception e, HttpServletRequest request)
    {
        log.error("S 请求处理失败，异常类型={}", e.getClass().getSimpleName());
        return AjaxResult.error(UNAVAILABLE);
    }

    /**
     * 自定义验证异常
     */
    @ExceptionHandler(BindException.class)
    public AjaxResult handleBindException(BindException e)
    {
        log.warn("U 请求参数校验未通过");
        if (e.getFieldError() != null && e.getFieldError().isBindingFailure())
        {
            return AjaxResult.error(INVALID);
        }
        return AjaxResult.error(e.hasErrors() ? e.getAllErrors().get(0).getDefaultMessage() : INVALID);
    }

    /**
     * 自定义验证异常
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Object handleMethodArgumentNotValidException(MethodArgumentNotValidException e)
    {
        return handleBindException(e);
    }

    /**
     * 演示模式异常
     */
    @ExceptionHandler(DemoModeException.class)
    public AjaxResult handleDemoModeException(DemoModeException e)
    {
        return AjaxResult.error("演示模式，不允许操作");
    }
}
