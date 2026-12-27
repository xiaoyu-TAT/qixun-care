package com.zzyl.nursing.assistant.data;

import com.zzyl.common.core.domain.R;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.assistant.AssistantPrivacy;
import com.zzyl.nursing.assistant.AssistantToolGuard.Viewer;
import com.zzyl.nursing.assistant.data.mapper.AssistantWorkMapper;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AssistantWorkService
{
    private static final int LIMIT = 20;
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

    public R<?> query(String action, String keyword, Viewer viewer)
    {
        String input = keyword.strip();
        if (!"全部".equals(input) && !input.matches("[1-9][0-9]{0,9}"))
            throw new ServiceException("请明确选择全部可见记录，或输入已确认的老人ID。", 400);
        Long elder = "全部".equals(input) ? null : Long.valueOf(input);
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
                throw new ServiceException("请选择可用的只读查询。", 400);
        }
        boolean more = rows.size() > LIMIT;
        String msg = rows.isEmpty() ? "没有符合条件的可见记录，请核对查询范围。" : "查询成功";
        if (more) msg = "仅显示前" + LIMIT + "条，请前往业务页面查看其余记录。";
        return R.ok(Map.of("date", start.toLocalDate().toString(), "items", AssistantPrivacy.take(rows, LIMIT),
            "hasMore", more), msg);
    }
}
