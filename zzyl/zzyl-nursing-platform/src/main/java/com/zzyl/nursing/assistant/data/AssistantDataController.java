package com.zzyl.nursing.assistant.data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.zzyl.common.annotation.Anonymous;
import com.zzyl.common.constant.HttpStatus;
import com.zzyl.common.core.domain.ApiResult;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.common.utils.SecurityUtils;
import com.zzyl.nursing.assistant.AssistantPrivacy;
import com.zzyl.nursing.assistant.AssistantToolGuard;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

/**
 * 为工作流回调和员工直接查询提供只读的护理业务接口。
 *
 * @author zzyl
 */
@Api(tags = "护理助手业务查询")
@Slf4j
@RestController
@RequestMapping(value = "/nursing/assistant", produces = MediaType.APPLICATION_JSON_VALUE)
public class AssistantDataController
{
    private final AssistantToolGuard guard;
    private final AssistantDataService service;
    private final AssistantWorkService work;

    public AssistantDataController(AssistantToolGuard guard, AssistantDataService service, AssistantWorkService work)
    {
        this.guard = guard;
        this.service = service;
        this.work = work;
    }

    @ApiOperation("按日期查询待探访预约")
    @PostMapping("/tools/reservations")
    public ApiResult<?> reservations(@RequestHeader(name = "X-Qixun-Token", required = false) String token,
                             @RequestHeader(name = "X-Qixun-User", required = false) String subject,
                             @Validated @RequestBody VisitQuery request)
    {
        guard.check(token, subject, 1);
        return service.reservations(request.getDate());
    }

    @ApiOperation("查询在住老人基本信息")
    @PostMapping("/tools/basic")
    public ApiResult<?> basic(@RequestHeader(name = "X-Qixun-Token", required = false) String token,
                      @RequestHeader(name = "X-Qixun-User", required = false) String subject,
                      @Validated @RequestBody ResidentQuery request)
    {
        guard.check(token, subject, 2);
        return service.basic(request.getKeyword());
    }

    @ApiOperation("查询在住老人最新健康评估")
    @PostMapping("/tools/health")
    public ApiResult<?> health(@RequestHeader(name = "X-Qixun-Token", required = false) String token,
                       @RequestHeader(name = "X-Qixun-User", required = false) String subject,
                       @Validated @RequestBody ResidentQuery request)
    {
        guard.check(token, subject, 4);
        return service.health(request.getKeyword());
    }

    /** 只登记三个固定的工作流回调，逐次验证独立凭据及当前员工权限。 */
    @Anonymous
    @ApiOperation("查询今日可见护理任务")
    @PostMapping("/tools/tasks")
    public ApiResult<?> tasks(@RequestHeader(name = "X-Qixun-Token", required = false) String token,
                       @RequestHeader(name = "X-Qixun-User", required = false) String subject,
                       @Validated @RequestBody ResidentQuery request)
    {
        return work.query("tasks", request.getKeyword(), guard.check(token, subject, 8));
    }

    @Anonymous
    @ApiOperation("查询本人收到的未完成报警")
    @PostMapping("/tools/alerts")
    public ApiResult<?> alerts(@RequestHeader(name = "X-Qixun-Token", required = false) String token,
                       @RequestHeader(name = "X-Qixun-User", required = false) String subject,
                       @Validated @RequestBody ResidentQuery request)
    {
        return work.query("alerts", request.getKeyword(), guard.check(token, subject, 16));
    }

    @Anonymous
    @ApiOperation("查询 30 天内到期的在住合同")
    @PostMapping("/tools/contracts")
    public ApiResult<?> contracts(@RequestHeader(name = "X-Qixun-Token", required = false) String token,
                       @RequestHeader(name = "X-Qixun-User", required = false) String subject,
                       @Validated @RequestBody ResidentQuery request)
    {
        return work.query("contracts", request.getKeyword(), guard.check(token, subject, 32));
    }

    @ApiOperation("不经过模型，按登录员工的权限直接查询")
    @PreAuthorize("@ss.hasPermi('nursing:assistant:chat')")
    @PostMapping("/lookup/{action}")
    public ApiResult<?> lookup(@PathVariable String action, @Validated @RequestBody ResidentQuery request)
    {
        var viewer = guard.signedIn(SecurityUtils.getLoginUser(), action);
        String keyword = request.getKeyword().strip();
        if (AssistantPrivacy.hasContact(keyword))
        {
            throw new ServiceException("请移除证件号、联系方式或链接后再查询。", HttpStatus.BAD_REQUEST);
        }
        switch (action)
        {
            case "reservations": return service.reservations(keyword);
            case "basic": return service.basic(keyword);
            case "health": return service.health(keyword);
            default: return work.query(action, keyword, viewer);
        }
    }

    @ExceptionHandler({ MethodArgumentNotValidException.class, HttpMessageNotReadableException.class })
    public ApiResult<?> badRequest()
    {
        return ApiResult.fail(HttpStatus.BAD_REQUEST, "请检查预约日期、老人姓名或老人ID后再查询。");
    }

    @ExceptionHandler(AuthenticationException.class)
    public ApiResult<?> expired()
    {
        return ApiResult.fail(HttpStatus.UNAUTHORIZED, "登录状态已过期，请重新登录后查询。");
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ApiResult<?> denied()
    {
        return ApiResult.fail(HttpStatus.FORBIDDEN, "没有该项查询权限，请联系管理员核对授权。");
    }

    @ExceptionHandler(ServiceException.class)
    public ApiResult<?> rejected(ServiceException error)
    {
        if (Integer.valueOf(HttpStatus.FORBIDDEN).equals(error.getCode()))
        {
            return denied();
        }
        if (Integer.valueOf(HttpStatus.BAD_REQUEST).equals(error.getCode()))
        {
            return ApiResult.fail(HttpStatus.BAD_REQUEST, error.getMessage());
        }
        return unavailable(error);
    }

    @ExceptionHandler(Exception.class)
    public ApiResult<?> unavailable(Exception error)
    {
        log.error("S 护理助手查询失败，异常类型={}", error.getClass().getSimpleName());
        return ApiResult.fail("服务暂时不可用，请稍后重试。若问题持续，请联系管理员。");
    }

    @Getter
    @Setter
    public static class VisitQuery
    {
        @NotBlank
        @Size(max = 10)
        private String date;
    }

    @Getter
    @Setter
    public static class ResidentQuery
    {
        @NotBlank
        @Size(max = 50)
        private String keyword;
    }
}
