package com.zzyl.nursing.care;

import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.care.mapper.CareFamilyMapper;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class CareFamilyService
{
    private static final int PAGE_SIZE = 10;
    private final CareFamilyMapper mapper;

    @Value
    public static class FeedbackPage
    {
        List<CareFamilyMapper.Feedback> records;
        boolean hasMore;
    }

    public FeedbackPage feedback(Long member, Long link, LocalDate day, int page, LocalDateTime now)
    {
        if (page < 1 || page > 100000 || (day != null && day.isAfter(now.toLocalDate())))
            throw new ServiceException("请选择今天或之前的日期，从第一页重新查询。");
        var scope = scope(member, link, now);
        LocalDateTime from = day == null ? scope.getSince() : day.atStartOfDay();
        LocalDateTime until = (day == null ? now.toLocalDate() : day).plusDays(1).atStartOfDay();
        var rows = mapper.feedback(scope, from, until, now, (page - 1) * PAGE_SIZE, PAGE_SIZE + 1);
        return new FeedbackPage(rows.subList(0, Math.min(rows.size(), PAGE_SIZE)), rows.size() > PAGE_SIZE);
    }

    private CareFamilyMapper.Scope scope(Long member, Long link, LocalDateTime now)
    {
        var scope = mapper.scope(member, link, now);
        if (scope == null)
            throw new ServiceException("你没有查看该家人护理记录的权限，请返回家人列表核对绑定和入住状态。", 403);
        return scope;
    }
}
