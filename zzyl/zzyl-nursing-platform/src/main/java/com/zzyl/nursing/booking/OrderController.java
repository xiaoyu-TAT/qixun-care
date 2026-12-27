package com.zzyl.nursing.booking;

import com.zzyl.common.annotation.Log;
import com.zzyl.common.core.controller.BaseController;
import com.zzyl.common.core.domain.AjaxResult;
import com.zzyl.common.core.page.TableDataInfo;
import com.zzyl.common.enums.BusinessType;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import java.time.LocalDate;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

/**
 * 供员工查询护理订单、登记服务进度和取消待服务订单。
 *
 * @author zzyl
 */
@Api(tags = "护理订单管理")
@RestController
@RequestMapping(value = "/nursing/order", produces = "application/json")
@RequiredArgsConstructor
public class OrderController extends BaseController
{
    private final CareOrderService service;

    @ApiOperation("按服务日期和状态查询订单和核账状态")
    @PreAuthorize("@ss.hasPermi('nursing:order:list')")
    @GetMapping("/list")
    public TableDataInfo<OrderView> list(
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
        @Validated OrderQuery query)
    {
        return getDataTable(service.staffList(query, date, getUserId()));
    }

    @ApiOperation("开始护理服务并登记服务人")
    @PreAuthorize("@ss.hasPermi('nursing:order:list') and @ss.hasPermi('nursing:order:start')")
    @Log(title = "开始护理服务", businessType = BusinessType.UPDATE, isSaveRequestData = false, isSaveResponseData = false)
    @PutMapping("/{id}/start")
    public AjaxResult start(@PathVariable Long id)
    {
        service.start(id, getUserId());
        return success();
    }

    @Getter
    @Setter
    public static class Interruption
    {
        @NotNull(message = "请填写中止原因。")
        @Pattern(regexp = "(?Us).*\\S.*", message = "请填写中止原因。")
        @Size(max = 200, message = "中止原因不能超过 200 个字符。")
        private String reason;
    }

    @ApiOperation("中止进行中的护理服务并记录原因")
    @PreAuthorize("@ss.hasPermi('nursing:order:list') and @ss.hasPermi('nursing:order:abort')")
    @Log(title = "中止护理服务", businessType = BusinessType.UPDATE, isSaveRequestData = false, isSaveResponseData = false)
    @PutMapping("/{id}/abort")
    public AjaxResult abort(@PathVariable Long id, @Validated @RequestBody Interruption form)
    {
        service.abort(id, getUserId(), form.getReason().strip());
        return success();
    }

    @Getter
    @Setter
    public static class Completion
    {
        @NotNull(message = "请填写服务完成记录。")
        @Pattern(regexp = "(?Us).*\\S.*", message = "请填写服务完成记录。")
        @Size(max = 200, message = "服务完成记录不能超过 200 个字符。")
        private String note;
    }

    @ApiOperation("记录已完成的护理服务并生成核对账单")
    @PreAuthorize("@ss.hasPermi('nursing:order:list') and @ss.hasPermi('nursing:order:complete')")
    @Log(title = "完成护理订单", businessType = BusinessType.UPDATE, isSaveRequestData = false, isSaveResponseData = false)
    @PutMapping("/{id}/complete")
    public AjaxResult complete(@PathVariable Long id, @Validated @RequestBody Completion form)
    {
        service.complete(id, getUserId(), form.getNote().strip());
        return success();
    }

    @ApiOperation("取消尚未履约的护理订单")
    @PreAuthorize("@ss.hasPermi('nursing:order:list') and @ss.hasPermi('nursing:order:cancel')")
    @Log(title = "取消护理订单", businessType = BusinessType.UPDATE, isSaveRequestData = false, isSaveResponseData = false)
    @PutMapping("/{id}/cancel")
    public AjaxResult cancel(@PathVariable Long id)
    {
        service.cancelPending(id, getUserId());
        return success();
    }
}
