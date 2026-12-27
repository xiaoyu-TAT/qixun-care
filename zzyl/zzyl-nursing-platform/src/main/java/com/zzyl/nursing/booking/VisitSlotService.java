package com.zzyl.nursing.booking;

import com.zzyl.common.constant.HttpStatus;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.booking.mapper.BookingSlotMapper;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

/**
 * 按上海时区查询到访余量，校验并保存预约时段配置。
 *
 * @author zzyl
 */
@Service
@RequiredArgsConstructor
public class VisitSlotService
{
    static final ZoneId SHANGHAI = ZoneId.of("Asia/Shanghai");
    private static final int LAST_QUERY_YEAR = 9998;
    private static final LocalTime FIRST_SLOT_TIME = LocalTime.of(8, 0);
    private static final LocalTime LAST_SLOT_TIME = LocalTime.of(18, 0);
    private static final int SLOT_INTERVAL_MINUTES = 30;
    private static final String INVALID_VISIT_TYPE = "请选择参观或探访。";

    private final BookingSlotMapper slots;

    public List<VisitSlot> day(LocalDate day)
    {
        return slots.day(day.atStartOfDay(), day.plusDays(1).atStartOfDay());
    }

    public List<Map<String, Number>> available(long time, int type)
    {
        if (type != 0 && type != 1)
        {
            throw new ServiceException(INVALID_VISIT_TYPE, HttpStatus.BAD_REQUEST);
        }
        LocalDate date = Instant.ofEpochMilli(time).atZone(SHANGHAI).toLocalDate();
        LocalDateTime now = LocalDateTime.now(SHANGHAI);
        if (date.isBefore(now.toLocalDate()) || date.getYear() > LAST_QUERY_YEAR)
        {
            return List.of();
        }
        return day(date).stream()
            .filter(s -> s.getType() == type && s.getEnabled() == 1 && s.getTime().isAfter(now))
            .map(s -> Map.<String, Number>of("time", s.getTime().atZone(SHANGHAI).toInstant().toEpochMilli(),
                "count", s.getCapacity() - s.getBooked()))
            .collect(Collectors.toList());
    }

    public void save(VisitSlot slot, Long user)
    {
        LocalTime time = slot.getTime().toLocalTime();
        if (time.isBefore(FIRST_SLOT_TIME) || time.isAfter(LAST_SLOT_TIME)
                || time.getMinute() % SLOT_INTERVAL_MINUTES != 0 || time.getSecond() != 0 || time.getNano() != 0)
        {
            throw new ServiceException("请选择 08:00 至 18:00 的整点或半点时段。", HttpStatus.BAD_REQUEST);
        }
        if (!slot.getTime().isAfter(LocalDateTime.now(SHANGHAI)))
        {
            throw new ServiceException("时段已经开始，请选择之后的时间。");
        }
        if (slot.getRevision() == null)
        {
            try
            {
                slots.add(slot, user);
            }
            catch (DuplicateKeyException e)
            {
                throw new ServiceException("该时段已创建，请刷新后调整名额。");
            }
        }
        else if (slots.edit(slot, user) != 1)
        {
            throw new ServiceException("时段已变更或名额少于已约人数，请刷新后重新填写。");
        }
    }
}
