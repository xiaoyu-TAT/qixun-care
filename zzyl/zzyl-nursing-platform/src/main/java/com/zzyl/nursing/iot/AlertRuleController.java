package com.zzyl.nursing.iot;

import com.zzyl.common.annotation.Log;
import com.zzyl.common.core.controller.BaseController;
import com.zzyl.common.core.domain.AjaxResult;
import com.zzyl.common.core.page.TableDataInfo;
import com.zzyl.common.enums.BusinessType;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

/**
 * 提供报警规则维护、可选设备查询和护理员分配接口。
 *
 * @author zzyl
 */
@Api(tags = "智能监测 · 报警规则")
@RestController
@RequestMapping("/alert-rule")
@RequiredArgsConstructor
public class AlertRuleController extends BaseController
{
    private final AlertRuleService rules;

    @ApiOperation("按名称、指标、产品和状态分页查询")
    @PreAuthorize("@ss.hasPermi('nursing:alertRule:list')")
    @GetMapping("/get-page")
    public TableDataInfo list(String alertRuleName, String productKey, String functionName, Integer status)
    {
        startPage();
        return getDataTable(rules.list(alertRuleName, productKey, functionName, status));
    }

    @ApiOperation("查询报警规则")
    @PreAuthorize("@ss.hasPermi('nursing:alertRule:list')")
    @GetMapping("/read/{id}")
    public AjaxResult read(@PathVariable Long id)
    {
        return success(rules.read(id));
    }

    @ApiOperation("查询可选设备")
    @PreAuthorize("@ss.hasAnyPermi('nursing:alertRule:add,nursing:alertRule:edit')")
    @GetMapping("/devices")
    public AjaxResult devices(@RequestParam String productKey)
    {
        return success(rules.options(productKey));
    }

    @ApiOperation("新增报警规则")
    @PreAuthorize("@ss.hasPermi('nursing:alertRule:add')")
    @Log(title = "报警规则", businessType = BusinessType.INSERT, isSaveRequestData = false)
    @PostMapping("/create")
    public AjaxResult create(@Validated @RequestBody AlertRule rule)
    {
        rules.save(null, rule, getUsername());
        return success(rule.getId());
    }

    @ApiOperation("修改报警规则")
    @PreAuthorize("@ss.hasPermi('nursing:alertRule:edit')")
    @Log(title = "报警规则", businessType = BusinessType.UPDATE, isSaveRequestData = false)
    @PutMapping("/update/{id}")
    public AjaxResult edit(@PathVariable Long id, @Validated @RequestBody AlertRule rule)
    {
        rules.save(id, rule, getUsername());
        return success();
    }

    @ApiOperation("启用或停用规则")
    @PreAuthorize("@ss.hasPermi('nursing:alertRule:edit')")
    @Log(title = "启停报警规则", businessType = BusinessType.UPDATE)
    @PutMapping("/status/{id}")
    public AjaxResult status(@PathVariable Long id, @RequestParam int status)
    {
        rules.status(id, status, getUsername());
        return success();
    }

    @ApiOperation("删除规则，保留历史报警")
    @PreAuthorize("@ss.hasPermi('nursing:alertRule:remove')")
    @Log(title = "报警规则", businessType = BusinessType.DELETE)
    @DeleteMapping("/delete/{id}")
    public AjaxResult remove(@PathVariable Long id)
    {
        rules.remove(id);
        return success();
    }

    @ApiOperation("查询接收岗位和护理分配")
    @PreAuthorize("@ss.hasPermi('nursing:alertRule:assign')")
    @GetMapping("/receivers")
    public AjaxResult recipients()
    {
        return success(rules.recipients());
    }

    @ApiOperation("设置在住老人的负责护理员")
    @PreAuthorize("@ss.hasPermi('nursing:alertRule:assign')")
    @Log(title = "分配报警护理员", businessType = BusinessType.UPDATE, isSaveRequestData = false)
    @PutMapping("/receivers/{id}")
    public AjaxResult assign(@PathVariable Long id, @Validated @RequestBody CareAssignment form)
    {
        rules.assign(id, form.getNurseIds());
        return success();
    }
}
