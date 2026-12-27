package com.zzyl.nursing.iot;

import com.zzyl.common.annotation.Log;
import com.zzyl.common.core.controller.BaseController;
import com.zzyl.common.core.domain.AjaxResult;
import com.zzyl.common.enums.BusinessType;
import com.zzyl.common.utils.SecurityUtils;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Positive;
import javax.validation.constraints.Size;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

/**
 * 提供报警值班进度查询、员工交接和主管转派接口。
 *
 * @author zzyl
 */
@Api(tags = "智能监测 · 报警值班")
@RestController
@RequestMapping("/alert-data/duty/{id}")
@RequiredArgsConstructor
public class AlertDutyController extends BaseController
{
    private static final String LIST = "@ss.hasPermi('nursing:alertData:list')";
    private static final String HANDLE = LIST + " and @ss.hasPermi('nursing:alertData:handle')";
    private final AlertDutyService duties;

    @GetMapping
    @ApiOperation("查看报警值班进度和可用接班人")
    @PreAuthorize(LIST)
    public AjaxResult detail(@PathVariable Long id)
    {
        return success(duties.detail(id, getUserId(), SecurityUtils.hasPermi("nursing:alertData:handle"),
            SecurityUtils.hasPermi("nursing:alertData:reassign")));
    }

    @PutMapping("/offer")
    @ApiOperation("向其他原收件人发起交班")
    @PreAuthorize(HANDLE)
    @Log(title = "报警交班", businessType = BusinessType.UPDATE, isSaveRequestData = false)
    public AjaxResult offer(@PathVariable Long id, @Validated @RequestBody Transfer form)
    {
        duties.offer(id, getUserId(), form.getVersion(), form.getTargetId(), form.getReason());
        return success();
    }

    @PutMapping("/withdraw")
    @ApiOperation("撤回尚未确认的交班")
    @PreAuthorize(HANDLE)
    @Log(title = "撤回报警交班", businessType = BusinessType.UPDATE, isSaveRequestData = false)
    public AjaxResult withdraw(@PathVariable Long id, @Validated @RequestBody Version form)
    {
        duties.withdraw(id, getUserId(), form.getVersion());
        return success();
    }

    @PutMapping("/accept")
    @ApiOperation("确认本人收到的交班")
    @PreAuthorize(HANDLE)
    @Log(title = "确认报警接班", businessType = BusinessType.UPDATE, isSaveRequestData = false)
    public AjaxResult accept(@PathVariable Long id, @Validated @RequestBody Version form)
    {
        duties.accept(id, getUserId(), form.getVersion());
        return success();
    }

    @PutMapping("/reassign")
    @ApiOperation("主管转派负责人已失效的报警")
    @PreAuthorize(LIST + " and @ss.hasPermi('nursing:alertData:reassign')")
    @Log(title = "报警转派", businessType = BusinessType.UPDATE, isSaveRequestData = false)
    public AjaxResult reassign(@PathVariable Long id, @Validated @RequestBody Transfer form)
    {
        duties.reassign(id, getUserId(), form.getVersion(), form.getTargetId(), form.getReason());
        return success();
    }

    @Getter
    @Setter
    public static class Version
    {
        @NotNull(message = "缺少交接版本，请刷新报警列表。")
        @Min(value = 0, message = "交接版本有误，请刷新报警列表。")
        private Long version;
    }

    @Getter
    @Setter
    public static class Transfer extends Version
    {
        @NotNull(message = "请选择接班人。")
        @Positive(message = "请重新选择接班人。")
        private Long targetId;
        @NotBlank(message = "请填写交接说明或转派原因。")
        @Size(max = 300, message = "交接说明或转派原因不能超过 300 个字符。")
        private String reason;
    }
}
