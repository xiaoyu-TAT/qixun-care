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
import com.zzyl.nursing.domain.Floor;
import com.zzyl.nursing.vo.TreeVo;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import io.swagger.annotations.ApiParam;

/**
 * 维护楼层信息，并按床位状态提供楼层、房间和床位的级联选项。
 *
 * @author zzyl
 */
@Api(tags = "楼层管理")
@RestController
@RequestMapping("/elder/floor")
public class FloorController extends BaseController
{
    private final FacilityService service;

    public FloorController(FacilityService service)
    {
        this.service = service;
    }

    @ApiOperation("查询楼层列表")
    @PreAuthorize("@ss.hasPermi('elder:floor:list')")
    @GetMapping("/list")
    public ApiResult<List<Floor>> list()
    {
        return ApiResult.ok(service.floors());
    }

    @ApiOperation("按床位状态查询楼层、房间和床位树")
    @PreAuthorize("@ss.hasAnyPermi('nursing:checkIn:add,nursing:checkIn:move,elder:floor:list')")
    @GetMapping("/getRoomAndBedByBedStatus/{status}")
    public ApiResult<List<TreeVo>> getRoomAndBedByBedStatus(@ApiParam("床位状态（0空闲，1已入住）") @PathVariable("status") int status)
    {
        return ApiResult.ok(service.bedTree(status));
    }

    @ApiOperation("查询楼层详情")
    @PreAuthorize("@ss.hasAnyPermi('elder:floor:query,elder:floor:edit')")
    @GetMapping("/{id}")
    public ApiResult<Floor> detail(@ApiParam("楼层ID") @PathVariable("id") Long id)
    {
        return ApiResult.ok(service.floor(id));
    }

    @ApiOperation("新增楼层")
    @PreAuthorize("@ss.hasPermi('elder:floor:add')")
    @Log(title = "楼层", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@ApiParam("楼层信息") @Validated @RequestBody Floor item)
    {
        item.setCreateBy(getUsername());
        return toAjax(service.saveFloor(item, false));
    }

    @ApiOperation("修改楼层")
    @PreAuthorize("@ss.hasPermi('elder:floor:edit')")
    @Log(title = "楼层", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@ApiParam("含ID的楼层信息") @Validated @RequestBody Floor item)
    {
        item.setUpdateBy(getUsername());
        return toAjax(service.saveFloor(item, true));
    }

    @ApiOperation("删除楼层")
    @PreAuthorize("@ss.hasPermi('elder:floor:remove')")
    @Log(title = "楼层", businessType = BusinessType.DELETE)
    @DeleteMapping("/{id}")
    public AjaxResult remove(@ApiParam("楼层ID") @PathVariable("id") Long id)
    {
        return toAjax(service.deleteFloor(id));
    }
}
