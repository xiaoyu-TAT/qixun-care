package com.zzyl.nursing.iot;

import com.zzyl.common.core.controller.BaseController;
import com.zzyl.common.core.domain.AjaxResult;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/**
 * 提供本人收到的报警在指定天数内的响应统计。
 *
 * @author zzyl
 */
@RestController
@RequestMapping("/alert-data")
@Api(tags = "智能监测 · 报警响应")
@RequiredArgsConstructor
public class AlertResponseController extends BaseController
{
    private final AlertResponseService response;

    @ApiOperation("查看本人收件箱近 7 天或 30 天的报警响应统计")
    @PreAuthorize("@ss.hasPermi('nursing:alertData:list')")
    @GetMapping("/response")
    public AjaxResult summary(@RequestParam(defaultValue = "7") int days)
    {
        return success(response.summary(getUserId(), days));
    }
}
