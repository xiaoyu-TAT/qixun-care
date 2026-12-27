package com.zzyl.nursing.assistant.data;

import com.zzyl.common.constant.HttpStatus;
import com.zzyl.common.core.domain.ApiResult;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.assistant.AssistantPrivacy;
import com.zzyl.nursing.assistant.AssistantToolGuard.Viewer;
import com.zzyl.nursing.assistant.data.mapper.AssistantWorkMapper;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 按员工可见范围查询今日任务、未完成报警和临期合同。
 *
 * @author zzyl
 */
@Service
@Transactional(readOnly = true)
public class AssistantWorkService
{
    private static final int LIMIT = 20;
    private static final String ALL_VISIBLE = "全部";
    private static final Pattern ELDER_ID = Pattern.compile("[1-9][0-9]{0,9}");
    private static final String TRUNCATED_RESULTS = "仅显示前" + LIMIT + "条，请前往业务页面查看其余记录。";
    private static final ZoneId LOCAL = ZoneId.of("Asia/Shanghai");
    private final AssistantWorkMapper mapper;
    private final Clock clock;

    @Autowired
    public AssistantWorkService(AssistantWorkMapper mapper)
    {
        this(mapper, Clock.system(LOCAL));
    }

    AssistantWorkService(AssistantWorkMapper mapper, Clock clock)
    {
        this.mapper = mapper;
        this.clock = clock.withZone(LOCAL);
    }

    public ApiResult<?> query(String action, String keyword, Viewer viewer)
    {
        String input = keyword.strip();
        boolean allVisible = ALL_VISIBLE.equals(input);
        if (!allVisible && !ELDER_ID.matcher(input).matches())
        {
            throw new ServiceException("请明确选择全部可见记录，或输入已确认的老人ID。", HttpStatus.BAD_REQUEST);
        }
        Long elder = allVisible ? null : Long.valueOf(input);
        LocalDateTime now = LocalDateTime.now(clock).withNano(0);
        LocalDateTime start = now.toLocalDate().atStartOfDay();
        List<Map<String, Object>> rows;
        switch (action)
        {
            case "tasks":
                rows = mapper.tasks(viewer.getUserId(), viewer.isManager(), elder, now, start, start.plusDays(1), LIMIT + 1);
                break;
            case "alerts":
                rows = mapper.alerts(viewer.getUserId(), elder, LIMIT + 1);
                break;
            case "contracts":
                rows = mapper.contracts(elder, now, start.plusDays(30), LIMIT + 1);
                break;
            default:
                throw new ServiceException("请选择可用的只读查询。", HttpStatus.BAD_REQUEST);
        }
        boolean more = rows.size() > LIMIT;
        String msg = rows.isEmpty() ? "没有符合条件的可见记录，请核对查询范围。" : "查询成功";
        if (more)
        {
            msg = TRUNCATED_RESULTS;
        }
        return ApiResult.ok(Map.of("date", start.toLocalDate().toString(), "items", AssistantPrivacy.take(rows, LIMIT),
            "hasMore", more), msg);
    }
}
