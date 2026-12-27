package com.zzyl.nursing.insights.brief;

import com.zzyl.common.core.controller.BaseController;
import com.zzyl.common.core.domain.AjaxResult;
import com.zzyl.common.utils.SecurityUtils;
import com.zzyl.nursing.insights.brief.BriefSummary.Summary;
import com.zzyl.nursing.insights.brief.CareBriefService.Snapshot;
import com.zzyl.nursing.insights.metrics.MetricWindow;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import java.util.Map;
import javax.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 按员工分工展示护理交班与执行回顾，生成摘要后重新核对统计结果。
 *
 * @author zzyl
 */
@Api(tags = "照护分析 · 交班和执行记录")
@RestController
@RequestMapping("/nursing/insights/brief")
@RequiredArgsConstructor
public class CareBriefController extends BaseController
{
    private static final String VIEW = "@ss.hasPermi('nursing:insights:list') and @ss.hasPermi('nursing:care:list')";
    private final CareBriefService briefs;
    private final BriefSummary summaries;

    @GetMapping
    @PreAuthorize(VIEW)
    @ApiOperation("按本次入住和分工汇总交班事项或执行记录")
    public AjaxResult view(@RequestParam(defaultValue = BriefWindow.SHIFT) String period,
                           @RequestParam(required = false) Long checkInId, HttpServletResponse response)
    {
        response.setHeader("Cache-Control", "no-store");
        Snapshot snapshot = read(period, checkInId);
        return result(snapshot, summaries.local(snapshot.getCounts(), snapshot.getWindow().isHandover()));
    }

    @PostMapping
    @PreAuthorize(VIEW + " and @ss.hasPermi('nursing:insights:summarize')")
    @ApiOperation("按系统统计生成摘要重点，不保存或修改护理任务")
    public AjaxResult summarize(@RequestParam(defaultValue = BriefWindow.SHIFT) String period,
                                @RequestParam(required = false) Long checkInId, HttpServletResponse response)
    {
        response.setHeader("Cache-Control", "no-store");
        Snapshot before = read(period, checkInId);
        boolean handover = before.getWindow().isHandover();
        Summary summary = summaries.arrange(before.getCounts(), handover);
        if (BriefSummary.SYSTEM_SOURCE.equals(summary.getSource()))
        {
            return result(before, summary);
        }

        // 模型调用不占用数据库连接。等待期间可能换班、完成任务或撤回交班。
        Snapshot current = read(period, checkInId);
        if (!current.getCounts().equals(before.getCounts())
            || !current.getWindow().getStart().equals(before.getWindow().getStart()))
        {
            summary = summaries.standard(current.getCounts(), handover, BriefSummary.UPDATED_SOURCE);
        }
        return result(current, summary);
    }

    private Snapshot read(String period, Long checkInId)
    {
        var window = new BriefWindow(period, checkInId, MetricWindow.now());
        return briefs.read(window, getUserId(), SecurityUtils.hasPermi("nursing:care:manage"));
    }

    private AjaxResult result(Snapshot snapshot, Summary summary)
    {
        return success(Map.of("snapshot", snapshot, "summary", summary));
    }
}
