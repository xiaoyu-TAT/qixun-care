package com.zzyl.nursing.insights.brief;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.assistant.DifyClient;
import com.zzyl.nursing.insights.brief.mapper.CareBriefMapper.Counts;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.springframework.stereotype.Service;

/** 模型负责选取复核重点，数量、状态和提示完全来自可核对的系统记录。 */
@Service
@RequiredArgsConstructor
public class BriefSummary
{
    private static final ObjectMapper JSON = new ObjectMapper()
        .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
        .enable(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY);
    private final DifyClient dify;

    @Value
    public static class Summary
    {
        String source;
        String overview;
        List<String> focus;
    }

    public Summary local(Counts counts, boolean handover)
    {
        return standard(counts, handover, "SYSTEM");
    }

    public Summary standard(Counts counts, boolean handover, String source)
    {
        return new Summary(source, overview(counts, handover), List.copyOf(topics(counts, handover).keySet()));
    }

    public Summary arrange(Counts counts, boolean handover)
    {
        var topics = topics(counts, handover);
        if (topics.isEmpty()) return local(counts, handover);
        try
        {
            String prompt = (handover ? "护理交班" : "护理执行回顾")
                + "。仅从非零统计中按复核优先顺序选择一至三个不同的英文键，不得调用工具。"
                + "overdue 超时待办，abnormal 异常记录，transferring 待接班确认，unassigned 未分配，"
                + "late 延后执行，carried 跨班遗留，upcoming 尚未到时，waiting 全部待执行，done 全部已执行。"
                + "只返回形如 {\"focus\":[\"键名\"]} 的 JSON，不含说明、数值或代码块。统计为 "
                + JSON.writeValueAsString(topics);
            List<String> focus = validate(dify.composeBrief(prompt), topics);
            if (!focus.isEmpty()) return new Summary("AI", overview(counts, handover), focus);
        }
        catch (ServiceException | JsonProcessingException ignored)
        {
            // 接口未配置、暂不可用或输出格式不合规时仅展示可复核的系统汇总。
        }
        return standard(counts, handover, "FALLBACK");
    }

    private static List<String> validate(String reply, Map<String, Long> topics) throws JsonProcessingException
    {
        var data = JSON.readTree(reply);
        if (data == null || !data.isObject() || data.size() != 1 || !data.path("focus").isArray()) return List.of();
        var keys = data.get("focus");
        if (keys.isEmpty() || keys.size() > 3) return List.of();
        var chosen = new LinkedHashSet<String>();
        for (var item : keys)
        {
            if (!item.isTextual() || !topics.containsKey(item.textValue()) || !chosen.add(item.textValue()))
                return List.of();
        }
        var focus = new LinkedHashSet<String>();
        if (topics.containsKey("overdue")) focus.add("overdue");
        if (topics.containsKey("abnormal")) focus.add("abnormal");
        focus.addAll(chosen);
        return List.copyOf(focus);
    }

    private static Map<String, Long> topics(Counts c, boolean handover)
    {
        Map<String, Long> topics = new LinkedHashMap<>();
        if (handover) topics.put("overdue", c.getOverdue());
        topics.put("abnormal", c.getAbnormal());
        if (handover)
        {
            topics.put("transferring", c.getTransferring());
            topics.put("unassigned", c.getUnassigned());
            topics.put("carried", c.getCarried());
            topics.put("upcoming", c.getUpcoming());
            topics.put("waiting", c.getWaiting());
        }
        topics.put("late", c.getLate());
        topics.put("done", c.getDone());
        topics.values().removeIf(n -> n == 0);
        return topics;
    }

    private static String overview(Counts c, boolean handover)
    {
        if (c.getDone() + c.getWaiting() == 0) return "所选范围暂无可汇总的护理记录。";
        String executed = "已执行 " + c.getDone() + " 项，其中异常 " + c.getAbnormal() + " 项，延后执行 "
            + c.getLate() + " 项。";
        if (!handover) return executed;
        return "待执行 " + c.getWaiting() + " 项，其中已超时 " + c.getOverdue() + " 项，尚未到时 "
            + c.getUpcoming() + " 项。" + executed;
    }
}
