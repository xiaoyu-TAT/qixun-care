package com.zzyl.nursing.iot;

import com.zzyl.common.core.controller.BaseController;
import com.zzyl.common.annotation.Log;
import com.zzyl.common.enums.BusinessType;
import com.zzyl.common.core.domain.AjaxResult;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import java.util.List;
import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Positive;
import javax.validation.constraints.Size;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

/**
 * 处理报警提醒的补收、回执和失败补发申请。
 *
 * @author zzyl
 */
@RestController
@RequestMapping("/alert-data/notices")
@Api(tags = "智能监测 · 报警提醒")
@RequiredArgsConstructor
@PreAuthorize("@ss.hasPermi('nursing:alertData:list')")
public class AlertDeliveryController extends BaseController
{
    private final AlertDeliveryService delivery;
    private static final String CAN_RETRY = "@ss.hasPermi('nursing:alertData:list') and @ss.hasPermi('nursing:alertData:retry')";

    @GetMapping("/failed")
    @PreAuthorize(CAN_RETRY)
    @ApiOperation("查看本人收件范围内重试耗尽的提醒")
    public AjaxResult failed()
    {
        return success(delivery.failed(getUserId()));
    }

    @PutMapping("/{id}/retry")
    @PreAuthorize(CAN_RETRY)
    @ApiOperation("将仍有效的提醒交给下轮调度补发")
    @Log(title = "补发报警提醒", businessType = BusinessType.UPDATE, isSaveRequestData = false)
    public AjaxResult retry(@PathVariable Long id)
    {
        delivery.retry(getUserId(), id);
        return success();
    }

    @GetMapping
    @ApiOperation("补收本人仍需处理的报警提醒")
    public AjaxResult pending()
    {
        return success(delivery.pending(getUserId()));
    }

    @PutMapping("/ack")
    @ApiOperation("确认浏览器已收到提醒，不变更接单状态")
    public AjaxResult acknowledge(@Validated @RequestBody Receipt form)
    {
        delivery.acknowledge(getUserId(), form.getIds());
        return success();
    }

    @Data
    public static class Receipt
    {
        @NotEmpty(message = "请选择要确认的提醒。")
        @Size(max = 50, message = "每次最多确认 50 条提醒。")
        private List<@NotNull(message = "请检查提醒编号。") @Positive(message = "请检查提醒编号。") Long> ids;
    }
}
