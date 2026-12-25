package com.zzyl.nursing.assistant.data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.zzyl.common.constant.HttpStatus;
import com.zzyl.common.core.domain.R;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.assistant.AssistantToolGuard;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

@Api(tags = "护理助手业务查询")
@Slf4j
@RestController
@RequestMapping("/nursing/assistant/tools")
public class AssistantDataController
{
    private final AssistantToolGuard guard;
    private final AssistantDataService service;

    public AssistantDataController(AssistantToolGuard guard, AssistantDataService service)
    {
        this.guard = guard;
        this.service = service;
    }

    @ApiOperation("按日期查询待探访预约")
    @PostMapping("/reservations")
    public R<?> reservations(@RequestHeader(name = "X-Qixun-Token", required = false) String token,
                             @RequestHeader(name = "X-Qixun-User", required = false) String subject,
                             @Validated @RequestBody VisitQuery request)
    {
        guard.check(token, subject, 1);
        return service.reservations(request.getDate());
    }

    @ApiOperation("查询在住老人基本信息")
    @PostMapping("/basic")
    public R<?> basic(@RequestHeader(name = "X-Qixun-Token", required = false) String token,
                      @RequestHeader(name = "X-Qixun-User", required = false) String subject,
                      @Validated @RequestBody ResidentQuery request)
    {
        guard.check(token, subject, 2);
        return service.basic(request.getKeyword());
    }

    @ApiOperation("查询在住老人最新健康评估")
    @PostMapping("/health")
    public R<?> health(@RequestHeader(name = "X-Qixun-Token", required = false) String token,
                       @RequestHeader(name = "X-Qixun-User", required = false) String subject,
                       @Validated @RequestBody ResidentQuery request)
    {
        guard.check(token, subject, 4);
        return service.health(request.getKeyword());
    }

    @ExceptionHandler({ MethodArgumentNotValidException.class, HttpMessageNotReadableException.class })
    public R<?> badRequest()
    {
        return R.fail(HttpStatus.BAD_REQUEST, "请检查预约日期、老人姓名或老人ID后再查询。");
    }

    @ExceptionHandler(ServiceException.class)
    public R<?> rejected(ServiceException error)
    {
        if (Integer.valueOf(HttpStatus.FORBIDDEN).equals(error.getCode()))
        {
            return R.fail(HttpStatus.FORBIDDEN, "没有该项查询权限，请联系管理员核对授权。");
        }
        if (Integer.valueOf(HttpStatus.BAD_REQUEST).equals(error.getCode()))
        {
            return R.fail(HttpStatus.BAD_REQUEST, error.getMessage());
        }
        return unavailable(error);
    }

    @ExceptionHandler(Exception.class)
    public R<?> unavailable(Exception error)
    {
        log.error("S 护理助手查询失败，异常类型={}", error.getClass().getSimpleName());
        return R.fail("服务暂时不可用，请稍后重试。若问题持续，请联系管理员。");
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
