package com.zzyl.nursing.iot;

import com.zzyl.common.core.domain.AjaxResult;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * 按楼层查询接入设备的房间、床位和在住老人读数。
 *
 * @author zzyl
 */
@Api(tags = "在住管理 · 智能床位")
@RestController
@RequiredArgsConstructor
@PreAuthorize("@ss.hasPermi('elder:floor:smart')")
public class SmartBedController
{
    private final SmartBedService service;

    @ApiOperation("仅返回已接入设备的楼层")
    @GetMapping("/elder/floor/getAllFloorsWithDevice")
    public AjaxResult floors()
    {
        return AjaxResult.success(service.floors());
    }

    @ApiOperation("查询本层的房间、床位、在住老人及设备读数")
    @GetMapping("/elder/room/getRoomsWithDeviceByFloorId/{floorId}")
    public AjaxResult rooms(@PathVariable Long floorId)
    {
        return AjaxResult.success(service.rooms(floorId));
    }
}
