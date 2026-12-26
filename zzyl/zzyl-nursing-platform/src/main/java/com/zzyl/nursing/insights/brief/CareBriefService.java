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
        var residents = mapper.residents(window, user, manager);
        if (window.getCheckInId() != null && residents.stream().noneMatch(r -> r.getCheckInId().equals(window.getCheckInId())))
            throw new ServiceException("该周期没有可查看的护理任务，请重新选择长者或刷新列表。", 403);
        if (residents.isEmpty()) return new Snapshot(window, residents, new Counts(), List.of());
        return new Snapshot(window, residents, mapper.counts(window, user, manager), mapper.sources(window, user, manager));
    }
}
