package com.zzyl.nursing.controller;

import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import com.zzyl.common.core.controller.BaseController;
import com.zzyl.common.core.domain.ApiResult;
import com.zzyl.nursing.service.DashboardService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;

/**
 * 根据当前用户的权限返回工作台统计数据。
 *
 * @author zzyl
 */
@Api(tags = "工作台")
@RestController
public class DashboardController extends BaseController
{
    private final DashboardService service;

    public DashboardController(DashboardService service)
    {
        this.service = service;
    }

    @ApiOperation("查询当前用户有权查看的工作台统计数据")
    @GetMapping("/nursing/dashboard")
    @PreAuthorize("@ss.hasAnyPermi('elder:floor:list,nursing:checkIn:list,nursing:project:list,nursing:plan:list,nursing:level:list')")
    public ApiResult<Map<String, Object>> overview()
    {
        return ApiResult.ok(service.overview(getLoginUser().getPermissions()));
    }
}
