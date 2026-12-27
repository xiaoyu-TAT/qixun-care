package com.zzyl.nursing.booking;

import com.zzyl.common.core.domain.AjaxResult;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import io.swagger.annotations.ApiParam;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

/**
 * 供家属查询和确认本人护理账单，确认操作不涉及付款。
 *
 * @author zzyl
 */
@Api(tags = "小程序 · 护理账单核对")
@RestController
@RequestMapping(value = "/member/bill", produces = "application/json")
@PreAuthorize("hasAuthority('MEMBER')")
@RequiredArgsConstructor
public class MemberBillController
{
    private final CareOrderService service;

    @ApiOperation("按成账月份、家人和核对状态查看本人账单")
    @GetMapping("/page")
    public AjaxResult page(@ApiParam(hidden = true) @AuthenticationPrincipal Long member, @Validated BillQuery query)
    {
        return BookingPage.memberResult(service.bills(member, query));
    }

    @ApiOperation("查看本人账单及对应的服务记录")
    @GetMapping("/{id:[0-9]+}")
    public AjaxResult detail(@ApiParam(hidden = true) @AuthenticationPrincipal Long member, @PathVariable Long id)
    {
        return AjaxResult.success(service.bill(member, id));
    }

    @ApiOperation("登记本人已核对账单，不涉及付款")
    @PutMapping("/{id}/confirm")
    public AjaxResult confirm(@ApiParam(hidden = true) @AuthenticationPrincipal Long member, @PathVariable Long id)
    {
        service.confirmBill(member, id);
        return AjaxResult.success();
    }
}
