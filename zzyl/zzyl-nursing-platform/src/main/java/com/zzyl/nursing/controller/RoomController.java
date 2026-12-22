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
import com.zzyl.nursing.domain.Room;

@RestController
@RequestMapping("/elder/room")
public class RoomController extends BaseController
{
    private final FacilityService service;

    public RoomController(FacilityService service)
    {
        this.service = service;
    }

    @PreAuthorize("@ss.hasPermi('elder:floor:list')")
    @GetMapping("/list")
    public AjaxResult list(Long floorId)
    {
        return success(service.rooms(floorId));
    }

    @PreAuthorize("@ss.hasPermi('elder:floor:list')")
    @GetMapping("/getRoomsByFloorId/{floorId}")
    public AjaxResult byFloor(@PathVariable("floorId") Long floorId)
    {
        return success(service.rooms(floorId));
    }

    @PreAuthorize("@ss.hasAnyPermi('nursing:checkIn:add,elder:floor:list')")
    @GetMapping("/one/{id}")
    public AjaxResult getRoomById(@PathVariable("id") Long id)
    {
        return success(service.roomPrice(id));
    }

    @PreAuthorize("@ss.hasAnyPermi('elder:floor:list,elder:room:query,elder:room:edit')")
    @GetMapping("/{id}")
    public AjaxResult detail(@PathVariable("id") Long id)
    {
        return success(service.room(id));
    }

    @PreAuthorize("@ss.hasPermi('elder:room:add')")
    @Log(title = "房间", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@Validated @RequestBody Room item)
    {
        item.setCreateBy(getUsername());
        return toAjax(service.saveRoom(item, false));
    }

    @PreAuthorize("@ss.hasPermi('elder:room:edit')")
    @Log(title = "房间", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@Validated @RequestBody Room item)
    {
        item.setUpdateBy(getUsername());
        return toAjax(service.saveRoom(item, true));
    }

    @PreAuthorize("@ss.hasPermi('elder:room:remove')")
    @Log(title = "房间", businessType = BusinessType.DELETE)
    @DeleteMapping("/{id}")
    public AjaxResult remove(@PathVariable("id") Long id)
    {
        return toAjax(service.deleteRoom(id));
    }
}
