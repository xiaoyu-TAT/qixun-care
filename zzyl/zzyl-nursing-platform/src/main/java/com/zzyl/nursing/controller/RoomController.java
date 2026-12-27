package com.zzyl.nursing.controller;

import java.util.List;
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
import com.zzyl.common.core.domain.ApiResult;
import com.zzyl.common.enums.BusinessType;
import com.zzyl.nursing.service.FacilityService;
import com.zzyl.nursing.domain.Room;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import io.swagger.annotations.ApiParam;

/**
 * 维护楼层下的房间，提供床位分布和入住计费所需的房间信息。
 *
 * @author zzyl
 */
@Api(tags = "房间管理")
@RestController
@RequestMapping("/elder/room")
public class RoomController extends BaseController
{
    private final FacilityService service;

    public RoomController(FacilityService service)
    {
        this.service = service;
    }

    @ApiOperation("查询房间及床位列表")
    @PreAuthorize("@ss.hasPermi('elder:floor:list')")
    @GetMapping("/list")
    public ApiResult<List<Room>> list(@ApiParam("楼层ID，留空时查询全部楼层") Long floorId)
    {
        return ApiResult.ok(service.rooms(floorId));
    }

    @ApiOperation("查询指定楼层的房间及床位")
    @PreAuthorize("@ss.hasPermi('elder:floor:list')")
    @GetMapping("/getRoomsByFloorId/{floorId}")
    public ApiResult<List<Room>> byFloor(@ApiParam("楼层ID") @PathVariable("floorId") Long floorId)
    {
        return ApiResult.ok(service.rooms(floorId));
    }

    @ApiOperation("查询入住计费用的房间信息和床位费")
    @PreAuthorize("@ss.hasAnyPermi('nursing:checkIn:add,nursing:checkIn:move,elder:floor:list')")
    @GetMapping("/one/{id}")
    public ApiResult<Room> getRoomById(@ApiParam("房间ID") @PathVariable("id") Long id)
    {
        return ApiResult.ok(service.roomPrice(id));
    }

    @ApiOperation("查询房间详情")
    @PreAuthorize("@ss.hasAnyPermi('elder:floor:list,elder:room:query,elder:room:edit')")
    @GetMapping("/{id}")
    public ApiResult<Room> detail(@ApiParam("房间ID") @PathVariable("id") Long id)
    {
        return ApiResult.ok(service.room(id));
    }

    @ApiOperation("新增房间")
    @PreAuthorize("@ss.hasPermi('elder:room:add')")
    @Log(title = "房间", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@ApiParam("房间信息") @Validated @RequestBody Room item)
    {
        item.setCreateBy(getUsername());
        return toAjax(service.saveRoom(item, false));
    }

    @ApiOperation("修改房间")
    @PreAuthorize("@ss.hasPermi('elder:room:edit')")
    @Log(title = "房间", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@ApiParam("含房间ID和所属楼层ID的房间信息") @Validated @RequestBody Room item)
    {
        item.setUpdateBy(getUsername());
        return toAjax(service.saveRoom(item, true));
    }

    @ApiOperation("删除房间")
    @PreAuthorize("@ss.hasPermi('elder:room:remove')")
    @Log(title = "房间", businessType = BusinessType.DELETE)
    @DeleteMapping("/{id}")
    public AjaxResult remove(@ApiParam("房间ID") @PathVariable("id") Long id)
    {
        return toAjax(service.deleteRoom(id));
    }
}
