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
import com.zzyl.common.exception.ServiceException;

@Api(tags = "智能监测 · 报警记录")
@RestController
@RequestMapping("/alert-data")
@RequiredArgsConstructor
public class AlertController extends BaseController
{
    private final AlertService alerts;

    @ApiOperation("分页查询当前用户收到的报警")
    @PreAuthorize("@ss.hasPermi('nursing:alertData:list')")
    @GetMapping("/pageQuery")
    public TableDataInfo inbox(AlertQuery query)
    {
        if (query.getStartTime() != null && query.getEndTime() != null && query.getStartTime().isAfter(query.getEndTime()))
            throw new ServiceException("开始时间不能晚于结束时间，请重新选择。");
        Long user = getUserId();
        startPage();
        return getDataTable(alerts.inbox(query, user));
    }

    @ApiOperation("处理本人收到且未处理的报警")
    @PreAuthorize("@ss.hasPermi('nursing:alertData:handle')")
    @Log(title = "处理报警", businessType = BusinessType.UPDATE, isSaveRequestData = false)
    @PutMapping("/handleAlertData/{id}")
    public AjaxResult resolve(@PathVariable Long id, @Validated @RequestBody AlertResolution form)
    {
        alerts.resolve(id, getUserId(), getUsername(), form.getProcessingResult());
        return success();
    }
}
