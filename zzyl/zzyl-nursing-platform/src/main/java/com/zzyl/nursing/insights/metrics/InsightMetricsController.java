package com.zzyl.nursing.insights.metrics;

import com.zzyl.common.core.controller.BaseController;
import com.zzyl.common.core.domain.AjaxResult;
import com.zzyl.common.utils.SecurityUtils;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import javax.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 按员工权限提供长者健康趋势和全院运营统计。
 *
 * @author zzyl
 */
@Api(tags = "照护分析 · 健康和运营统计")
@RestController
@RequestMapping("/nursing/insights")
@RequiredArgsConstructor
public class InsightMetricsController extends BaseController
{
    private static final String VIEW = "@ss.hasPermi('nursing:insights:list') and @ss.hasPermi('nursing:care:list')";
    private static final String OPERATIONS = VIEW
        + " and @ss.hasPermi('nursing:care:manage') and @ss.hasPermi('nursing:insights:operations')";

    private final HealthMetrics health;
    private final OperationsMetrics operations;

    @ApiOperation("列出有权查看的在住长者，指定入住编号后查询其手表趋势")
    @PreAuthorize(VIEW)
    @GetMapping("/health")
    public AjaxResult health(@RequestParam(required = false) Long checkInId,
                             @RequestParam(defaultValue = "7") int days, HttpServletResponse response)
    {
        response.setHeader("Cache-Control", "no-store");
        var window = new MetricWindow(days, MetricWindow.now());
        Long user = getUserId();
        boolean manager = SecurityUtils.hasPermi("nursing:care:manage");
        if (checkInId == null)
        {
            return success(health.residents(user, manager, window.getNow()));
        }
        return success(health.report(user, manager, checkInId, window));
    }

    @ApiOperation("分日汇总近七天或三十天的全院运营数据")
    @PreAuthorize(OPERATIONS)
    @GetMapping("/operations")
    public AjaxResult operations(@RequestParam(defaultValue = "7") int days, HttpServletResponse response)
    {
        response.setHeader("Cache-Control", "no-store");
        return success(operations.report(new MetricWindow(days, MetricWindow.now())));
    }
}
