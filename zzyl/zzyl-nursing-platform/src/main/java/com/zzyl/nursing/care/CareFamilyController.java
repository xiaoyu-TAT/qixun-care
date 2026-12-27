package com.zzyl.nursing.care;

import com.zzyl.common.core.controller.BaseController;
import com.zzyl.common.core.domain.AjaxResult;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import io.swagger.annotations.ApiParam;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * 家属端按绑定关系查询护理反馈与周报的接口。
 *
 * @author zzyl
 */
@Api(tags = "小程序 · 家人护理")
@RestController
@RequestMapping("/member/care")
@PreAuthorize("hasAuthority('MEMBER')")
@RequiredArgsConstructor
public class CareFamilyController extends BaseController
{
    private final CareFamilyService care;

    @ApiOperation("按执行日分页查询本人已绑定家人的护理反馈")
    @GetMapping("/{link}/feedback")
    public AjaxResult feedback(@ApiParam(hidden = true) @AuthenticationPrincipal Long member,
                               @PathVariable Long link,
                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate day,
                               @RequestParam(defaultValue = "1") int pageNum)
    {
        return success(care.feedback(member, link, day, pageNum, LocalDateTime.now(ZoneId.of("Asia/Shanghai"))));
    }

    @ApiOperation("查询本人已绑定家人的近七日护理和手表指标")
    @GetMapping("/{link}/week")
    public AjaxResult week(@ApiParam(hidden = true) @AuthenticationPrincipal Long member,
                           @PathVariable Long link,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end)
    {
        return success(care.week(member, link, end, LocalDateTime.now(ZoneId.of("Asia/Shanghai"))));
    }
}
