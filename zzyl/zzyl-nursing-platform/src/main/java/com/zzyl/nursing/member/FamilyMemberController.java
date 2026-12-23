package com.zzyl.nursing.member;

import com.zzyl.common.core.domain.AjaxResult;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.dto.UserLoginRequestDto;
import com.zzyl.nursing.service.FamilyMemberService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import io.swagger.annotations.ApiParam;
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
 * 处理小程序登录和当前会员的预约查询。
 *
 * @author zzyl
 */
@Api(tags = "小程序家属")
@RestController
@RequestMapping(value = "/member", produces = MediaType.APPLICATION_JSON_VALUE)
public class FamilyMemberController
{
    private final FamilyMemberService service;

    public FamilyMemberController(FamilyMemberService service)
    {
        this.service = service;
    }

    @ApiOperation("微信登录并同步授权手机号")
    @PostMapping("/user/login")
    public AjaxResult login(@Validated @RequestBody UserLoginRequestDto request)
    {
        return AjaxResult.success(service.login(request));
    }

    @ApiOperation("当前会员今天取消的参观预约次数")
    @GetMapping("/reservation/cancelled-count")
    public AjaxResult cancelledCount(@ApiParam(hidden = true) @AuthenticationPrincipal Long memberId)
    {
        return AjaxResult.success(service.cancelledToday(memberId));
    }

    /** 默认参数绑定异常中可能包含一次性凭证，避免原始请求进入日志。 */
    @ExceptionHandler({ MethodArgumentNotValidException.class, HttpMessageNotReadableException.class })
    public ResponseEntity<AjaxResult> invalidRequest()
    {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON)
            .body(AjaxResult.error(400, "请重新进行微信登录和手机号授权"));
    }

    @ExceptionHandler(ServiceException.class)
    public ResponseEntity<AjaxResult> loginFailed(ServiceException error)
    {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(AjaxResult.error(error.getMessage()));
    }
}
