package com.zzyl.nursing.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.zzyl.common.annotation.Log;
import com.zzyl.common.core.controller.BaseController;
import com.zzyl.common.core.domain.AjaxResult;
import com.zzyl.common.enums.BusinessType;
import com.zzyl.nursing.service.FacilityService;
import com.zzyl.nursing.domain.Floor;

@RestController
@RequestMapping("/elder/floor")
public class FloorController extends BaseController
{
    private final FacilityService service;

    public FloorController(FacilityService service)
    {
        this.service = service;
    }

    @PreAuthorize("@ss.hasPermi('elder:floor:list')")
    @GetMapping("/list")
    public AjaxResult list()
    {
        return success(service.floors());
    }

    @PreAuthorize("@ss.hasAnyPermi('nursing:checkIn:add,elder:floor:list')")
    @GetMapping("/getRoomAndBedByBedStatus/{status}")
    public AjaxResult getRoomAndBedByBedStatus(@PathVariable("status") int status)
    {
        return success(service.bedTree(status));
    }

    @PreAuthorize("@ss.hasAnyPermi('elder:floor:query,elder:floor:edit')")
    @GetMapping("/{id}")
    public AjaxResult detail(@PathVariable("id") Long id)
    {
        return success(service.floor(id));
    }

    @PreAuthorize("@ss.hasPermi('elder:floor:add')")
    @Log(title = "楼层", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@Validated @RequestBody Floor item)
    {
        item.setCreateBy(getUsername());
        return toAjax(service.saveFloor(item, false));
    }

    @PreAuthorize("@ss.hasPermi('elder:floor:edit')")
    @Log(title = "楼层", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@Validated @RequestBody Floor item)
    {
        item.setUpdateBy(getUsername());
        return toAjax(service.saveFloor(item, true));
    }

    @PreAuthorize("@ss.hasPermi('elder:floor:remove')")
    @Log(title = "楼层", businessType = BusinessType.DELETE)
    @DeleteMapping("/{id}")
    public AjaxResult remove(@PathVariable("id") Long id)
    {
        return toAjax(service.deleteFloor(id));
    }
}
