package com.zzyl.nursing.care;

import com.zzyl.common.annotation.Log;
import com.zzyl.common.core.controller.BaseController;
import com.zzyl.common.core.domain.AjaxResult;
import com.zzyl.common.enums.BusinessType;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

/**
 * 查询和整体保存护理周排班。
 *
 * @author zzyl
 */
@Api(tags = "护理周排班")
@RestController
@RequestMapping("/nursing/care/rotation")
@RequiredArgsConstructor
public class CareRotationController extends BaseController
{
    private static final String MANAGE = "@ss.hasPermi('nursing:care:list') and @ss.hasPermi('nursing:care:manage')";
    private final CareRotationService service;

    @ApiOperation("查看周排班和可选护理员")
    @PreAuthorize(MANAGE)
    @GetMapping
    public AjaxResult detail()
    {
        return success(service.detail());
    }

    @ApiOperation("整体保存周排班，仅用于后续新生成的任务")
    @PreAuthorize(MANAGE)
    @Log(title = "护理周排班", businessType = BusinessType.UPDATE, isSaveRequestData = false)
    @PutMapping
    public AjaxResult save(@Validated @RequestBody CareRotation form)
    {
        service.save(form, getUserId());
        return success();
    }
}
