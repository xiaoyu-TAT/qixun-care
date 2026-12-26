package com.zzyl.nursing.booking;

import com.zzyl.common.core.domain.AjaxResult;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import io.swagger.annotations.ApiParam;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@Api(tags = "小程序 · 护理订单")
@RestController
@RequestMapping(value = "/member/orders", produces = "application/json")
@PreAuthorize("hasAuthority('MEMBER')")
@RequiredArgsConstructor
public class MemberOrderController
{
    private final CareOrderService service;

    @ApiOperation("核对服务项目、费用和在住家人")
    @PostMapping("/check")
    public AjaxResult quote(@ApiParam(hidden = true) @AuthenticationPrincipal Long member,
                            @Validated @RequestBody OrderForm form)
    {
        return AjaxResult.success(service.quote(member, form));
    }

    @ApiOperation("提交护理订单")
    @PostMapping
    public AjaxResult submit(@ApiParam(hidden = true) @AuthenticationPrincipal Long member,
                             @Validated @RequestBody OrderForm.Submit form)
    {
        return AjaxResult.success(Map.of("id", service.submit(member, form)));
    }
}
