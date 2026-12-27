package com.zzyl.nursing.insights.brief;

import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.insights.brief.mapper.CareBriefMapper;
import com.zzyl.nursing.insights.brief.mapper.CareBriefMapper.Counts;
import com.zzyl.nursing.insights.brief.mapper.CareBriefMapper.Evidence;
import com.zzyl.nursing.insights.brief.mapper.CareBriefMapper.Resident;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 在同一只读事务中读取可选长者、护理统计及复核依据。
 *
 * @author zzyl
 */
@Service
@RequiredArgsConstructor
public class CareBriefService
{
    private final CareBriefMapper mapper;

    @Value
    public static class Snapshot
    {
        BriefWindow window;
        List<Resident> residents;
        Counts counts;
        List<Evidence> sources;
    }

    @Transactional(readOnly = true)
    public Snapshot read(BriefWindow window, Long user, boolean manager)
    {
        // 切换同一栏目的统计周期时保留有权查看的长者，窄周期无任务时展示空结果。
        var choices = new BriefWindow(window.isHandover() ? BriefWindow.TODAY : BriefWindow.MONTH, null, window.getNow());
        var residents = mapper.residents(choices, user, manager);
        if (window.getCheckInId() != null && residents.stream().noneMatch(r -> r.getCheckInId().equals(window.getCheckInId())))
        {
            throw new ServiceException("该周期没有可查看的护理任务，请重新选择长者或刷新列表。", 403);
        }
        if (residents.isEmpty())
        {
            return new Snapshot(window, residents, new Counts(), List.of());
        }
        return new Snapshot(window, residents, mapper.counts(window, user, manager), mapper.sources(window, user, manager));
    }
}
