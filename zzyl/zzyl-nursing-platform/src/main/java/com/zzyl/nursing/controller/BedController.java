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
import com.zzyl.nursing.domain.Bed;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import io.swagger.annotations.ApiParam;

/**
 * 管理房间内的床位，修改和删除只允许操作空闲床位。
 *
 * @author zzyl
 */
@Api(tags = "床位管理")
@RestController
@RequestMapping("/elder/bed")
public class BedController extends BaseController
{
    private final FacilityService service;

    public BedController(FacilityService service)
    {
        this.service = service;
    }

    @ApiOperation("查询床位列表")
    @PreAuthorize("@ss.hasPermi('elder:floor:list')")
    @GetMapping("/list")
    public ApiResult<List<Bed>> list(@ApiParam("房间ID，留空时查询全部床位") Long roomId)
    {
        return ApiResult.ok(service.beds(roomId));
    }

    @ApiOperation("查询床位详情")
    @PreAuthorize("@ss.hasAnyPermi('elder:floor:list,elder:bed:query,elder:bed:edit')")
    @GetMapping("/{id}")
    public ApiResult<Bed> detail(@ApiParam("床位ID") @PathVariable("id") Long id)
    {
        return ApiResult.ok(service.bed(id));
    }

    @ApiOperation("新增床位")
    @PreAuthorize("@ss.hasPermi('elder:bed:add')")
    @Log(title = "床位", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@ApiParam("床位信息") @Validated @RequestBody Bed item)
    {
        item.setCreateBy(getUsername());
        return toAjax(service.saveBed(item, false));
    }

    @ApiOperation("修改空闲床位")
    @PreAuthorize("@ss.hasPermi('elder:bed:edit')")
    @Log(title = "床位", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@ApiParam("含床位ID和所属房间ID的床位信息") @Validated @RequestBody Bed item)
    {
        item.setUpdateBy(getUsername());
        return toAjax(service.saveBed(item, true));
    }

    @ApiOperation("删除空闲床位")
    @PreAuthorize("@ss.hasPermi('elder:bed:remove')")
    @Log(title = "床位", businessType = BusinessType.DELETE)
    @DeleteMapping("/{id}")
    public AjaxResult remove(@ApiParam("床位ID") @PathVariable("id") Long id)
    {
        return toAjax(service.deleteBed(id));
    }
}
