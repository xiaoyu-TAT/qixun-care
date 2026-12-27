package com.zzyl.nursing.iot;

import com.github.pagehelper.PageHelper;
import com.zzyl.common.constant.HttpStatus;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.booking.BookingPage;
import com.zzyl.nursing.iot.mapper.MemberHealthMapper;
import com.zzyl.nursing.mapper.FamilyMemberMapper;
import com.zzyl.nursing.vo.MemberContractVo;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

/**
 * 按家属与本次入住的关联限定合同摘要和手表数据的可见范围。
 *
 * @author zzyl
 */
@Service
@RequiredArgsConstructor
public class MemberHealthService
{
    private static final Set<String> HEALTH = Set.of("HeartRate", "xueyang", "BodyTemp");
    private static final String FAMILY_BINDING_NOT_FOUND_MESSAGE = "该绑定不存在，请刷新家人列表后重试。";
    private static final String INVALID_WATCH_METRIC_MESSAGE = "请重新选择手表健康指标。";

    private final MemberHealthMapper mapper;
    private final FamilyMemberMapper members;

    public void bind(Long member, FamilyBinding form)
    {
        try
        {
            if (mapper.bind(member, form) == 0)
            {
                if (!members.hasPhone(member))
                {
                    throw new ServiceException("请先绑定入住合同登记的家属手机号，再绑定家人。");
                }
                throw new ServiceException("未匹配到有效入住合同，请核对老人信息及合同登记的家属手机号。");
            }
        }
        catch (DuplicateKeyException e)
        {
            throw new ServiceException("已绑定该老人，请返回我的家人查看。");
        }
    }

    public void unbind(Long member, Long id)
    {
        if (mapper.unbind(member, id) == 0)
        {
            throw new ServiceException(FAMILY_BINDING_NOT_FOUND_MESSAGE);
        }
    }

    public List<MemberElder> family(Long member)
    {
        return mapper.family(member);
    }

    public List<MemberContractVo> contracts(Long member, BookingPage query)
    {
        PageHelper.startPage(query.getPageNum(), query.getPageSize());
        return mapper.contracts(member);
    }

    public List<PropertyReading> properties(Long member, String iotId)
    {
        return mapper.properties(scope(member, iotId));
    }

    public HealthScope scope(Long member, String iotId)
    {
        HealthScope scope = mapper.scope(member, iotId);
        if (scope == null)
        {
            throw new ServiceException("你没有查看该设备的权限，请核对家属绑定和入住状态。", HttpStatus.FORBIDDEN);
        }
        return scope;
    }

    public List<HealthPoint> series(Long member, String iotId, String function, long start, long end, boolean week)
    {
        HealthScope scope = scope(member, iotId);
        LocalDateTime from = range(function, start, end, week ? 7 : 1);
        LocalDateTime to = from.plusDays(week ? 7 : 1);
        int slots = week ? 7 : 24;
        List<HealthPoint> result = new ArrayList<>(slots);
        for (int i = 0; i < slots; i++)
        {
            result.add(new HealthPoint(i, null));
        }
        for (HealthPoint point : mapper.statistics(scope, function, from, to, week))
        {
            result.set(point.getSlot(), point);
        }
        return result;
    }

    public LocalDateTime range(String function, long start, long end, int days)
    {
        if (!HEALTH.contains(function))
        {
            throw new ServiceException(INVALID_WATCH_METRIC_MESSAGE);
        }
        LocalDateTime from = localDay(start);
        LocalDateTime last = localDay(end);
        if (end < start || !from.plusDays(days - 1L).equals(last))
        {
            throw new ServiceException("请选择完整的一天或连续七天。");
        }
        return from;
    }

    public LocalDateTime localDay(long millis)
    {
        return Instant.ofEpochMilli(millis).atZone(IotTime.ZONE).toLocalDate().atStartOfDay();
    }

    public List<AlertRecord> alerts(HealthScope scope, String function, LocalDateTime from, LocalDateTime to)
    {
        return mapper.alerts(scope, function, from, to);
    }
}
