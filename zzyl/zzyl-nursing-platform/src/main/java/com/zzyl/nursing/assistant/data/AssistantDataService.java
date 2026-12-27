package com.zzyl.nursing.assistant.data;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.zzyl.common.constant.HttpStatus;
import com.zzyl.common.core.domain.ApiResult;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.assistant.AssistantPrivacy;
import com.zzyl.nursing.assistant.data.mapper.AssistantDataMapper;

/**
 * 为护理助手提供只读查询。同名消歧与后续详情读取使用同一事务。
 *
 * @author zzyl
 */
@Service
@Transactional(readOnly = true)
public class AssistantDataService
{
    private static final ZoneId LOCAL_ZONE = ZoneId.of("Asia/Shanghai");
    private static final String VISIT_TODAY = "今天";
    private static final String VISIT_TOMORROW = "明天";
    private static final LocalDate FIRST_VISIT_DAY = LocalDate.of(1000, 1, 1);
    /** 按次日零点作为查询上界，最后一天需留给区间终点。 */
    private static final LocalDate VISIT_END_EXCLUSIVE = LocalDate.of(9999, 12, 31);
    private static final String RESIDENT_NAME_FIELD = "name";
    private static final int VISIT_LIMIT = 20;
    private static final int CANDIDATE_LIMIT = 5;
    private static final int SUMMARY_LIMIT = 120;
    private static final String EMPTY_ASSESSMENT_SUMMARY = "暂无摘要";
    private static final String PRIVATE_ASSESSMENT_NOTICE = "摘要含个人信息，请在院内查看评估详情。";
    private static final Pattern PRIVATE_INFO = Pattern.compile(
        "身份证|证件号|电话|手机|住址|地址|住在|联系人|邮箱|@|https?://|(?:[0-9０-９][\\s-]*){7}", Pattern.CASE_INSENSITIVE);

    private final AssistantDataMapper mapper;

    public AssistantDataService(AssistantDataMapper mapper)
    {
        this.mapper = mapper;
    }

    public ApiResult<?> reservations(String date)
    {
        LocalDate day = visitDay(date.strip());
        List<Map<String, Object>> rows = mapper.visits(day, day.plusDays(1), VISIT_LIMIT + 1);
        boolean more = rows.size() > VISIT_LIMIT;
        String message = rows.isEmpty() ? "当天没有待探访预约。" : "查询成功";
        if (more)
        {
            message = "当天预约较多，仅显示按时间排序的前" + VISIT_LIMIT + "条。";
        }
        return ApiResult.ok(Map.of("date", day.toString(), "items", AssistantPrivacy.take(rows, VISIT_LIMIT),
            "hasMore", more), message);
    }

    public ApiResult<?> basic(String keyword)
    {
        return resident(keyword.strip(), false);
    }

    public ApiResult<?> health(String keyword)
    {
        return resident(keyword.strip(), true);
    }

    private ApiResult<?> resident(String keyword, boolean health)
    {
        Long id = keyword.chars().allMatch(Character::isDigit) ? residentId(keyword) : null;
        List<Map<String, Object>> matches = mapper.candidates(id, id == null ? keyword : null, CANDIDATE_LIMIT + 1);
        if (matches.isEmpty())
        {
            return ApiResult.ok(Map.of(), "未找到在住老人，请核对姓名或老人ID。");
        }
        if (matches.size() > 1)
        {
            boolean more = matches.size() > CANDIDATE_LIMIT;
            List<?> candidates = AssistantPrivacy.take(matches, CANDIDATE_LIMIT);
            String message = more ? "同名老人较多，仅列出前" + CANDIDATE_LIMIT + "位。" : "有多位同名老人。";
            return ApiResult.ok(Map.of("candidates", candidates, "hasMore", more), message + "请提供老人ID后再查询。");
        }

        long residentId = ((Number) matches.get(0).get("id")).longValue();
        if (!health)
        {
            Map<String, Object> data = mapper.basic(residentId, LocalDate.now(LOCAL_ZONE));
            return data == null ? ApiResult.ok(Map.of(), "未找到入住信息，请核对老人ID。") : ApiResult.ok(AssistantPrivacy.mask(data));
        }
        Map<String, Object> report = mapper.health(residentId);
        if (report == null)
        {
            return ApiResult.ok(Map.of("id", residentId), "暂无匹配的健康评估，请向护理负责人核实。");
        }
        Map<String, Object> result = AssistantPrivacy.mask(report);
        String summary = (String) report.get("summary");
        if (summary != null && report.get(RESIDENT_NAME_FIELD) instanceof String)
        {
            summary = summary.replace((String) report.get(RESIDENT_NAME_FIELD), (String) result.get(RESIDENT_NAME_FIELD));
        }
        result.put("id", residentId);
        result.put("summary", brief(summary));
        return ApiResult.ok(result);
    }

    private static LocalDate visitDay(String date)
    {
        LocalDate today = LocalDate.now(LOCAL_ZONE);
        if (VISIT_TODAY.equals(date))
        {
            return today;
        }
        if (VISIT_TOMORROW.equals(date))
        {
            return today.plusDays(1);
        }
        try
        {
            LocalDate day = LocalDate.parse(date);
            if (!day.isBefore(FIRST_VISIT_DAY) && day.isBefore(VISIT_END_EXCLUSIVE))
            {
                return day;
            }
        }
        catch (DateTimeParseException ignored)
        {
            // 日期格式不符和不存在的日历日期给出同一条输入提示。
        }
        throw new ServiceException("请输入今天、明天或有效日期，例如2026-01-31。", HttpStatus.BAD_REQUEST);
    }

    private static long residentId(String keyword)
    {
        try
        {
            long id = Long.parseLong(keyword);
            if (id > 0)
            {
                return id;
            }
        }
        catch (NumberFormatException ignored)
        {
            // 超长数字不能回退为姓名查询。
        }
        throw new ServiceException("请核对老人ID后再查询。", HttpStatus.BAD_REQUEST);
    }

    /** 摘要是自由文本，可能包含联系方式等与本次查询无关的个人信息。 */
    private static String brief(String summary)
    {
        if (summary == null || summary.isBlank())
        {
            return EMPTY_ASSESSMENT_SUMMARY;
        }
        if (PRIVATE_INFO.matcher(summary).find())
        {
            return PRIVATE_ASSESSMENT_NOTICE;
        }
        String text = summary.strip().replaceAll("\\s+", " ");
        return text.codePointCount(0, text.length()) <= SUMMARY_LIMIT
            ? text : text.substring(0, text.offsetByCodePoints(0, SUMMARY_LIMIT)) + "…";
    }
}
