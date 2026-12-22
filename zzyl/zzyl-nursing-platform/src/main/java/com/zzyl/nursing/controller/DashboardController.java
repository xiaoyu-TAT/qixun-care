package com.zzyl.nursing.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import com.zzyl.common.core.controller.BaseController;
import com.zzyl.common.core.domain.AjaxResult;
import com.zzyl.nursing.service.DashboardService;

@RestController
public class DashboardController extends BaseController
{
    private final DashboardService service;

    public DashboardController(DashboardService service)
    {
        this.service = service;
    }

    @GetMapping("/nursing/dashboard")
    @PreAuthorize("@ss.hasAnyPermi('elder:floor:list,nursing:checkIn:list,nursing:project:list,nursing:plan:list,nursing:level:list')")
    public AjaxResult overview()
    {
        return success(service.overview(getLoginUser().getPermissions()));
    }
}
