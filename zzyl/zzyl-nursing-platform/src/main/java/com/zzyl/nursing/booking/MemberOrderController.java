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

/**
 * 供家属核价、下单、取消待服务订单和评价已完成的服务。
 *
 * @author zzyl
 */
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

    @ApiOperation("按状态查询本人订单")
    @GetMapping("/order/page")
    public AjaxResult page(@ApiParam(hidden = true) @AuthenticationPrincipal Long member, @Validated OrderQuery query)
    {
        return BookingPage.memberResult(service.memberList(member, query));
    }

    @ApiOperation("查看本人订单和服务记录")
    @GetMapping("/{id:[0-9]+}")
    public AjaxResult detail(@ApiParam(hidden = true) @AuthenticationPrincipal Long member, @PathVariable Long id)
    {
        return AjaxResult.success(service.memberOrder(member, id));
    }

    @ApiOperation("评价本人已完成的护理订单")
    @PostMapping("/{id}/review")
    public AjaxResult review(@ApiParam(hidden = true) @AuthenticationPrincipal Long member, @PathVariable Long id,
                             @Validated @RequestBody OrderForm.Review form)
    {
        String note = form.getReviewNote();
        service.review(member, id, form.getRating().intValueExact(), note == null ? null : note.strip());
        return AjaxResult.success();
    }

    @ApiOperation("取消本人待服务订单")
    @PostMapping("/{id}/cancel")
    public AjaxResult cancel(@ApiParam(hidden = true) @AuthenticationPrincipal Long member, @PathVariable Long id)
    {
        service.cancelOwn(member, id);
        return AjaxResult.success();
    }
}
