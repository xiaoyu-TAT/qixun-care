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
import com.zzyl.nursing.domain.Bed;

@RestController
@RequestMapping("/elder/bed")
public class BedController extends BaseController
{
    private final FacilityService service;

    public BedController(FacilityService service)
    {
        this.service = service;
    }

    @PreAuthorize("@ss.hasPermi('elder:floor:list')")
    @GetMapping("/list")
    public AjaxResult list(Long roomId)
    {
        return success(service.beds(roomId));
    }

    @PreAuthorize("@ss.hasAnyPermi('elder:floor:list,elder:bed:query,elder:bed:edit')")
    @GetMapping("/{id}")
    public AjaxResult detail(@PathVariable("id") Long id)
    {
        return success(service.bed(id));
    }

    @PreAuthorize("@ss.hasPermi('elder:bed:add')")
    @Log(title = "床位", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@Validated @RequestBody Bed item)
    {
        item.setCreateBy(getUsername());
        return toAjax(service.saveBed(item, false));
    }

    @PreAuthorize("@ss.hasPermi('elder:bed:edit')")
    @Log(title = "床位", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@Validated @RequestBody Bed item)
    {
        item.setUpdateBy(getUsername());
        return toAjax(service.saveBed(item, true));
    }

    @PreAuthorize("@ss.hasPermi('elder:bed:remove')")
    @Log(title = "床位", businessType = BusinessType.DELETE)
    @DeleteMapping("/{id}")
    public AjaxResult remove(@PathVariable("id") Long id)
    {
        return toAjax(service.deleteBed(id));
    }
}
