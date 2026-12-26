package com.zzyl.nursing.booking;

import com.zzyl.common.annotation.Log;
import com.zzyl.common.core.controller.BaseController;
import com.zzyl.common.core.domain.AjaxResult;
import com.zzyl.common.enums.BusinessType;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@Api(tags = "到访预约管理")
@RestController
@RequestMapping(value = "/nursing/reservation", produces = "application/json")
@RequiredArgsConstructor
public class ReservationController extends BaseController
{
    private final VisitSlotService slots;

    @ApiOperation("按日期查询已配置的预约时段和占用数")
    @PreAuthorize("@ss.hasPermi('nursing:reservation:list')")
    @GetMapping("/slots")
    public AjaxResult day(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date)
    {
        return success(slots.day(date));
    }

    @ApiOperation("开放、调整或暂停预约时段")
    @PreAuthorize("@ss.hasPermi('nursing:reservation:list') and @ss.hasPermi('nursing:reservation:edit')")
    @Log(title = "维护预约时段", businessType = BusinessType.UPDATE, isSaveRequestData = false)
    @PutMapping("/slots")
    public AjaxResult save(@Validated @RequestBody VisitSlot form)
    {
        slots.save(form, getUserId());
        return success();
    }
}
