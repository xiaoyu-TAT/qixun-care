package com.zzyl.nursing.iot;

import com.zzyl.common.core.controller.BaseController;
import com.zzyl.common.core.domain.AjaxResult;
import com.zzyl.common.core.page.TableDataInfo;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理端的设备历史读数分页和单项指标趋势查询接口。
 *
 * @author zzyl
 */
@Api(tags = "智能监测 · 设备历史数据")
@RestController
@RequestMapping("/nursing/data")
@RequiredArgsConstructor
public class DeviceDataController extends BaseController
{
    private final ReportService reports;

    @ApiOperation("按设备、属性和上报时间分页查询")
    @PreAuthorize("@ss.hasPermi('nursing:data:list')")
    @GetMapping("/list")
    public TableDataInfo list(DataQuery query)
    {
        query.checkRange();
        startPage();
        return getDataTable(reports.list(query));
    }

    @ApiOperation("按时间顺序返回所选时段内最近 1000 个数据点")
    @PreAuthorize("@ss.hasPermi('nursing:data:list')")
    @GetMapping("/series")
    public AjaxResult series(DataQuery query)
    {
        query.checkRange();
        return success(reports.series(query));
    }
}
