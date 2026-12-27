package com.zzyl.nursing.booking;

import com.zzyl.common.core.controller.BaseController;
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
 * 供家属查询开放时段、预约到访和取消本人的预约。
 *
 * @author zzyl
 */
@Api(tags = "小程序 · 到访预约")
@RestController
@RequestMapping(value = "/member/reservation", produces = "application/json")
@PreAuthorize("hasAuthority('MEMBER')")
@RequiredArgsConstructor
public class MemberReservationController extends BaseController
{
    private final VisitSlotService slots;
    private final ReservationService reservations;

    @ApiOperation("按日期和类型查询开放时段及余量")
    @GetMapping("/countByTime")
    public AjaxResult available(@RequestParam long time, @RequestParam(defaultValue = "0") int type)
    {
        return success(slots.available(time, type));
    }

    @ApiOperation("预约参观或探访当前绑定的家人")
    @PostMapping
    public AjaxResult submit(@ApiParam(hidden = true) @AuthenticationPrincipal Long member,
                             @Validated @RequestBody ReservationForm form)
    {
        reservations.reserve(member, form);
        return success();
    }

    @ApiOperation("分页查询本人的预约")
    @GetMapping("/page")
    public AjaxResult page(@ApiParam(hidden = true) @AuthenticationPrincipal Long member,
                           @Validated ReservationQuery query)
    {
        return BookingPage.memberResult(reservations.list(query, member, null));
    }

    @ApiOperation("取消本人尚未开始的预约")
    @PutMapping("/{id}/cancel")
    public AjaxResult cancel(@ApiParam(hidden = true) @AuthenticationPrincipal Long member, @PathVariable Long id)
    {
        reservations.cancel(member, id);
        return success();
    }
}
