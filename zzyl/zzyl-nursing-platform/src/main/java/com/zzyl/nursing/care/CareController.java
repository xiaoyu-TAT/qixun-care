package com.zzyl.nursing.care;

import com.zzyl.common.annotation.Log;
import com.zzyl.common.core.controller.BaseController;
import com.zzyl.common.core.domain.AjaxResult;
import com.zzyl.common.core.page.TableDataInfo;
import com.zzyl.common.enums.BusinessType;
import com.zzyl.common.utils.SecurityUtils;
import com.zzyl.nursing.task.CareTaskJob;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import java.time.LocalDateTime;
import java.time.ZoneId;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

/**
 * 管理端护理任务的排期、分配、执行和交接班接口。
 *
 * @author zzyl
 */
@Api(tags = "护理执行")
@RestController
@RequestMapping("/nursing/care")
@RequiredArgsConstructor
public class CareController extends BaseController
{
    private static final String LIST = "@ss.hasPermi('nursing:care:list')";
    private static final String MANAGE = LIST + " and @ss.hasPermi('nursing:care:manage')";
    private static final String EXECUTE = LIST + " and @ss.hasPermi('nursing:care:execute')";
    private final CareOperations operations;
    private final CareTaskJob job;

    @ApiOperation("分页查看护理任务和未完成交班清单")
    @PreAuthorize(LIST)
    @GetMapping("/list")
    public TableDataInfo list(@Validated CareQuery query)
    {
        Long user = getUserId();
        boolean manage = manager();
        startPage();
        return getDataTable(operations.list(query, user, manage, now()));
    }

    @ApiOperation("补排当天护理任务")
    @PreAuthorize(MANAGE)
    @Log(title = "补排护理任务", businessType = BusinessType.INSERT, isSaveResponseData = false)
    @PostMapping("/generate")
    public AjaxResult generate()
    {
        return success(job.refresh());
    }

    @ApiOperation("查看最近一轮自动排期和当日最近一次失败")
    @PreAuthorize(MANAGE)
    @GetMapping("/schedule")
    public AjaxResult schedule()
    {
        return success(job.latest());
    }

    @ApiOperation("查询可分配护理员")
    @PreAuthorize(LIST + " and @ss.hasAnyPermi('nursing:care:manage,nursing:care:execute')")
    @GetMapping("/{id}/nurses")
    public AjaxResult nurses(@PathVariable Long id)
    {
        return success(operations.nurses(id, getUserId(), manager(), now()));
    }

    @ApiOperation("分配或转派护理任务")
    @PreAuthorize(MANAGE)
    @Log(title = "分配护理任务", businessType = BusinessType.UPDATE, isSaveRequestData = false)
    @PutMapping("/{id}/assign")
    public AjaxResult assign(@PathVariable Long id, @Validated @RequestBody CareRequest.Assignment form)
    {
        operations.assign(id, getUserId(), form, now());
        return success();
    }

    @ApiOperation("记录本人负责的护理任务执行结果")
    @PreAuthorize(EXECUTE)
    @Log(title = "护理任务执行", businessType = BusinessType.UPDATE, isSaveRequestData = false)
    @PutMapping("/{id}/execute")
    public AjaxResult execute(@PathVariable Long id, @Validated @RequestBody CareRequest.Execution form)
    {
        operations.execute(id, getUserId(), form, now());
        return success();
    }

    @ApiOperation("发起护理交班")
    @PreAuthorize(EXECUTE)
    @Log(title = "发起护理交班", businessType = BusinessType.UPDATE, isSaveRequestData = false)
    @PutMapping("/{id}/handover")
    public AjaxResult handover(@PathVariable Long id, @Validated @RequestBody CareRequest.Target form)
    {
        operations.handover(id, getUserId(), form, now());
        return success();
    }

    @ApiOperation("确认接班")
    @PreAuthorize(EXECUTE)
    @Log(title = "确认护理接班", businessType = BusinessType.UPDATE, isSaveRequestData = false)
    @PutMapping("/{id}/confirm")
    public AjaxResult confirm(@PathVariable Long id, @Validated @RequestBody CareRequest form)
    {
        operations.confirm(id, getUserId(), form, now());
        return success();
    }

    @ApiOperation("原负责人撤回交班")
    @PreAuthorize(EXECUTE)
    @Log(title = "撤回护理交班", businessType = BusinessType.UPDATE, isSaveRequestData = false)
    @PutMapping("/{id}/withdraw")
    public AjaxResult withdraw(@PathVariable Long id, @Validated @RequestBody CareRequest form)
    {
        operations.withdraw(id, getUserId(), form, now());
        return success();
    }

    @ApiOperation("查看任务分配与交班历史")
    @PreAuthorize(LIST)
    @GetMapping("/{id}/history")
    public AjaxResult history(@PathVariable Long id)
    {
        return success(operations.history(id, getUserId(), manager(), now()));
    }

    private static boolean manager()
    {
        return SecurityUtils.hasPermi("nursing:care:manage");
    }

    private static LocalDateTime now()
    {
        return LocalDateTime.now(ZoneId.of("Asia/Shanghai"));
    }
}
