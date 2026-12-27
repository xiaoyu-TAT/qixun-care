package com.zzyl.nursing.iot;

import com.github.pagehelper.PageInfo;
import com.zzyl.common.core.controller.BaseController;
import com.zzyl.common.core.domain.AjaxResult;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import io.swagger.annotations.ApiParam;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

/**
 * 家属端的家人绑定、手表读数和指标异常查询接口。
 *
 * @author zzyl
 */
@Api(tags = "小程序 · 家人健康数据")
@RestController
@RequestMapping("/member/user")
@PreAuthorize("hasAuthority('MEMBER')")
@RequiredArgsConstructor
public class MemberHealthController extends BaseController
{
    private final MemberHealthService health;

    @ApiOperation("绑定当前入住合同下的家人")
    @PostMapping("/add")
    public AjaxResult bind(@ApiParam(hidden = true) @AuthenticationPrincipal Long member,
                           @Validated @RequestBody FamilyBinding form)
    {
        health.bind(member, form);
        return success();
    }

    @ApiOperation("解除本人的家属绑定")
    @DeleteMapping("/deleteById")
    public AjaxResult unbind(@ApiParam(hidden = true) @AuthenticationPrincipal Long member, @RequestParam Long id)
    {
        health.unbind(member, id);
        return success();
    }

    @ApiOperation("查询本人绑定的在住家人")
    @GetMapping("/my")
    public AjaxResult mine(@ApiParam(hidden = true) @AuthenticationPrincipal Long member)
    {
        // 预约选择器用关联 id 和 elderName，服务页用 elderVo。选择家人时无需传递手表信息。
        return success(health.family(member).stream().map(elder -> Map.of(
            "id", elder.getMid(), "elderId", elder.getElderId(), "elderName", elder.getName(),
            "elderVo", Map.of("elderId", elder.getElderId(), "name", elder.getName())
        )).collect(Collectors.toList()));
    }

    @ApiOperation("分页查询本人绑定的在住家人及手表")
    @GetMapping("/list-by-page")
    public AjaxResult page(@ApiParam(hidden = true) @AuthenticationPrincipal Long member)
    {
        startPage();
        List<MemberElder> rows = health.family(member);
        AjaxResult result = success(rows);
        result.put("total", new PageInfo<>(rows).getTotal());
        return result;
    }

    @ApiOperation("查询家人手表最新上报")
    @GetMapping("/queryServiceProperties/{iotId}")
    public AjaxResult properties(@ApiParam(hidden = true) @AuthenticationPrincipal Long member, @PathVariable String iotId)
    {
        return success(health.properties(member, iotId));
    }

    @ApiOperation("按小时统计一天的手表数据")
    @GetMapping("/queryDeviceDataListByDay")
    public AjaxResult day(@ApiParam(hidden = true) @AuthenticationPrincipal Long member, @RequestParam String iotId,
                          @RequestParam String functionId, @RequestParam long startTime, @RequestParam long endTime)
    {
        return success(health.series(member, iotId, functionId, startTime, endTime, false));
    }

    @ApiOperation("按天统计连续七天的手表数据")
    @GetMapping("/queryDeviceDataListByWeek")
    public AjaxResult week(@ApiParam(hidden = true) @AuthenticationPrincipal Long member, @RequestParam String iotId,
                           @RequestParam String functionId, @RequestParam long startTime, @RequestParam long endTime)
    {
        return success(health.series(member, iotId, functionId, startTime, endTime, true));
    }

    @ApiOperation("查询本人家属的指标异常记录")
    @GetMapping("/pageQueryAlertData")
    public AjaxResult alerts(@ApiParam(hidden = true) @AuthenticationPrincipal Long member, @RequestParam String iotId,
                             @RequestParam String functionId, @RequestParam long startTime, @RequestParam long endTime)
    {
        HealthScope scope = health.scope(member, iotId);
        LocalDateTime last = health.localDay(endTime);
        int days = health.localDay(startTime).equals(last) ? 1 : 7;
        LocalDateTime start = health.range(functionId, startTime, endTime, days);
        startPage();
        List<AlertRecord> rows = health.alerts(scope, functionId, start, last.plusDays(1));
        return success(Map.of("records", rows, "total", new PageInfo<>(rows).getTotal()));
    }
}
