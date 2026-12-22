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
import com.zzyl.common.core.page.TableDataInfo;
import com.zzyl.nursing.domain.RoomType;

@RestController
@RequestMapping("/elder/roomType")
public class RoomTypeController extends BaseController
{
    private final FacilityService service;

    public RoomTypeController(FacilityService service)
    {
        this.service = service;
    }

    @PreAuthorize("@ss.hasPermi('elder:roomType:list')")
    @GetMapping("/list")
    public TableDataInfo list(RoomType query)
    {
        startPage();
        return getDataTable(service.types(query));
    }

    @PreAuthorize("@ss.hasAnyPermi('elder:roomType:list,elder:floor:list,elder:room:add,elder:room:edit')")
    @GetMapping("/listAll")
    public AjaxResult options()
    {
        RoomType enabled = new RoomType();
        enabled.setStatus(1);
        return success(service.types(enabled));
    }

    @PreAuthorize("@ss.hasAnyPermi('elder:roomType:query,elder:roomType:edit')")
    @GetMapping("/{id}")
    public AjaxResult detail(@PathVariable("id") Long id)
    {
        return success(service.type(id));
    }

    @PreAuthorize("@ss.hasPermi('elder:roomType:add')")
    @Log(title = "房型", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@Validated @RequestBody RoomType item)
    {
        item.setCreateBy(getUsername());
        return toAjax(service.saveType(item, false));
    }

    @PreAuthorize("@ss.hasPermi('elder:roomType:edit')")
    @Log(title = "房型", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@Validated @RequestBody RoomType item)
    {
        item.setUpdateBy(getUsername());
        return toAjax(service.saveType(item, true));
    }

    @PreAuthorize("@ss.hasPermi('elder:roomType:remove')")
    @Log(title = "房型", businessType = BusinessType.DELETE)
    @DeleteMapping("/{id}")
    public AjaxResult remove(@PathVariable("id") Long id)
    {
        return toAjax(service.deleteType(id));
    }
}
