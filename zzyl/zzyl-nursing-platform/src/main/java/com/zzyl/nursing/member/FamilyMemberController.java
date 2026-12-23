package com.zzyl.nursing.member;

import com.zzyl.common.core.domain.AjaxResult;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.dto.BindPhoneRequestDto;
import com.zzyl.nursing.dto.UserLoginRequestDto;
import com.zzyl.nursing.service.FamilyMemberService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import io.swagger.annotations.ApiParam;
import javax.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 处理小程序登录、当前会员手机号绑定和预约查询。
 *
 * @author zzyl
 */
@Api(tags = "小程序家属")
@Slf4j
@RestController
@RequestMapping(value = "/member", produces = MediaType.APPLICATION_JSON_VALUE)
public class FamilyMemberController
{
    private final FamilyMemberService service;

    public FamilyMemberController(FamilyMemberService service)
    {
        this.service = service;
    }

    @ApiOperation("使用微信登录凭证登录")
    @PostMapping("/user/login")
    public AjaxResult login(@Validated @RequestBody UserLoginRequestDto request)
    {
        return AjaxResult.success(service.login(request));
    }

    @ApiOperation("查询当前会员是否已绑定手机号")
    @GetMapping("/user/phone")
    public AjaxResult hasPhone(@ApiParam(hidden = true) @AuthenticationPrincipal Long memberId)
    {
        return AjaxResult.success(service.hasPhone(memberId));
    }

    @ApiOperation("绑定当前会员微信授权的手机号")
    @PostMapping("/user/phone")
    public AjaxResult bindPhone(@ApiParam(hidden = true) @AuthenticationPrincipal Long memberId,
                                @Validated @RequestBody BindPhoneRequestDto request)
    {
        service.bindPhone(memberId, request.getPhoneCode());
        return AjaxResult.success(true);
    }

    @ApiOperation("当前会员今天取消的参观预约次数")
    @GetMapping("/reservation/cancelled-count")
    public AjaxResult cancelledCount(@ApiParam(hidden = true) @AuthenticationPrincipal Long memberId)
    {
        return AjaxResult.success(service.cancelledToday(memberId));
    }

    /** 默认参数绑定异常中可能包含一次性凭证，避免原始请求进入日志。 */
    @ExceptionHandler({ MethodArgumentNotValidException.class, HttpMessageNotReadableException.class })
    public ResponseEntity<AjaxResult> invalidRequest(HttpServletRequest request)
    {
        String message = request.getRequestURI().endsWith("/phone") ? "请重新授权手机号。" : "请重新进行微信登录。";
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON)
            .body(AjaxResult.error(400, message));
    }

    @ExceptionHandler(ServiceException.class)
    public ResponseEntity<AjaxResult> memberFailed(ServiceException error)
    {
        int code = error.getCode() == null ? 500 : error.getCode();
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(AjaxResult.error(code, error.getMessage()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<AjaxResult> unavailable(Exception error)
    {
        log.error("S 小程序会员请求失败，异常类型={}", error.getClass().getSimpleName());
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON)
            .body(AjaxResult.error("服务暂时不可用，请稍后重试。若问题持续，请联系管理员。"));
    }
}
