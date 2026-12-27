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
import com.zzyl.common.core.page.TableDataInfo;
import com.zzyl.nursing.domain.RoomType;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiImplicitParam;
import io.swagger.annotations.ApiImplicitParams;
import io.swagger.annotations.ApiOperation;
import io.swagger.annotations.ApiParam;

/**
 * 维护房型容量与价格，提供新建房间时可选的启用房型。
 *
 * @author zzyl
 */
@Api(tags = "房型管理")
@RestController
@RequestMapping("/elder/roomType")
public class RoomTypeController extends BaseController
{
    private final FacilityService service;

    public RoomTypeController(FacilityService service)
    {
        this.service = service;
    }

    @ApiOperation("分页查询房型列表")
    @PreAuthorize("@ss.hasPermi('elder:roomType:list')")
    @GetMapping("/list")
    @ApiImplicitParams({
        @ApiImplicitParam(name = "pageNum", value = "页码", paramType = "query", dataTypeClass = Integer.class),
        @ApiImplicitParam(name = "pageSize", value = "每页条数", paramType = "query", dataTypeClass = Integer.class)
    })
    public TableDataInfo<RoomType> list(@ApiParam("房型名称和启用状态") RoomType query)
    {
        startPage();
        return getDataTable(service.types(query));
    }

    @ApiOperation("查询已启用的房型")
    @PreAuthorize("@ss.hasAnyPermi('elder:roomType:list,elder:floor:list,elder:room:add,elder:room:edit')")
    @GetMapping("/listAll")
    public ApiResult<List<RoomType>> options()
    {
        RoomType enabled = new RoomType();
        enabled.setStatus(1);
        return ApiResult.ok(service.types(enabled));
    }

    @ApiOperation("查询房型详情")
    @PreAuthorize("@ss.hasAnyPermi('elder:roomType:query,elder:roomType:edit')")
    @GetMapping("/{id}")
    public ApiResult<RoomType> detail(@ApiParam("房型ID") @PathVariable("id") Long id)
    {
        return ApiResult.ok(service.type(id));
    }

    @ApiOperation("新增房型")
    @PreAuthorize("@ss.hasPermi('elder:roomType:add')")
    @Log(title = "房型", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@ApiParam("房型信息") @Validated @RequestBody RoomType item)
    {
        item.setCreateBy(getUsername());
        return toAjax(service.saveType(item, false));
    }

    @ApiOperation("修改房型")
    @PreAuthorize("@ss.hasPermi('elder:roomType:edit')")
    @Log(title = "房型", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@ApiParam("含ID的房型信息") @Validated @RequestBody RoomType item)
    {
        item.setUpdateBy(getUsername());
        return toAjax(service.saveType(item, true));
    }

    @ApiOperation("删除房型")
    @PreAuthorize("@ss.hasPermi('elder:roomType:remove')")
    @Log(title = "房型", businessType = BusinessType.DELETE)
    @DeleteMapping("/{id}")
    public AjaxResult remove(@ApiParam("房型ID") @PathVariable("id") Long id)
    {
        return toAjax(service.deleteType(id));
    }
}
