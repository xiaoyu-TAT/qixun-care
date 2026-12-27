package com.zzyl.nursing.care;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 保存、预览和调度共用同一组规则。只展开确定的时点，不按频次推测间隔。
 *
 * @author zzyl
 */
public final class CareSchedule
{
    private static final int DAILY = 0;
    private static final int WEEKLY = 1;
    private static final int MONTHLY = 2;
    private static final int PREVIEW_DAYS = 3;
    private static final int MAX_NEXT_SLOT_OFFSET_DAYS = 62;
    private static final String MISSING_EXECUTION_TIME_MESSAGE = "请填写执行时间。";
    private static final String SLOT_SEPARATOR_REGEX = "[,，、;；]";
    private static final String DATE_SEPARATOR = "/";
    private static final Pattern TIME = Pattern.compile("(?:[01]?[0-9]|2[0-3]):[0-5][0-9](?::[0-5][0-9])?");
    private final int cycle;
    private final Map<Integer, TreeSet<LocalTime>> slots = new HashMap<>();

    private CareSchedule(int cycle)
    {
        this.cycle = cycle;
    }

    public static CareSchedule parse(Integer cycle, Integer frequency, String expression)
    {
        if (cycle == null || cycle < DAILY || cycle > MONTHLY || frequency == null || frequency < 1)
        {
            throw new IllegalArgumentException("请核对执行周期并填写正整数频次。");
        }
        if (expression == null || expression.isBlank())
        {
            throw new IllegalArgumentException(MISSING_EXECUTION_TIME_MESSAGE);
        }
        CareSchedule schedule = new CareSchedule(cycle);
        int count = 0;
        int maxFieldsPerSlot = cycle == DAILY ? 1 : 2;
        for (String part : expression.split(SLOT_SEPARATOR_REGEX, -1))
        {
            String[] fields = part.strip().split("@", -1);
            if (fields.length > maxFieldsPerSlot)
            {
                throw new IllegalArgumentException("请核对周期和日期格式，每日计划只需填写时点。");
            }
            String time = fields[fields.length - 1].strip();
            if (!TIME.matcher(time).matches())
            {
                throw new IllegalArgumentException("请用 08:00 或 08:00:00 格式填写时点，多次用顿号分隔。");
            }
            LocalTime value = LocalTime.parse(time.indexOf(':') == 1 ? "0" + time : time);
            if (fields.length == 1)
            {
                if (cycle != DAILY && frequency != 1)
                {
                    throw new IllegalArgumentException("每周或每月多次时，请为每个时点指定日期，例如 1/3@08:30。");
                }
                // 0 代表不指定日号，周/月单次在展开时再按原入住日计算。
                schedule.add(0, value);
                count++;
                continue;
            }
            for (String token : fields[0].split(DATE_SEPARATOR, -1))
            {
                int date = token.matches("[0-9]{1,2}") ? Integer.parseInt(token) : 0;
                if (date < 1 || date > (cycle == WEEKLY ? 7 : 31))
                {
                    throw new IllegalArgumentException(cycle == WEEKLY ? "请用 1 至 7 指定星期。" : "请用 1 至 31 指定日号。");
                }
                schedule.add(date, value);
                count++;
            }
        }
        if (count != frequency)
        {
            throw new IllegalArgumentException("已填 " + count + " 个时点，频次为 " + frequency + " 次，请补齐时点或调整频次。");
        }
        return schedule;
    }

    private void add(int date, LocalTime time)
    {
        if (!slots.computeIfAbsent(date, unused -> new TreeSet<>()).add(time))
        {
            throw new IllegalArgumentException("同一天的时点重复，请删除重复项并核对频次。");
        }
    }

    static List<LocalTime> times(LocalDate anchor, LocalDate day, int cycle, int frequency, String expression)
    {
        return parse(cycle, frequency, expression).on(anchor, day);
    }

    private List<LocalTime> on(LocalDate anchor, LocalDate day)
    {
        int index = 0;
        if (cycle == WEEKLY)
        {
            index = day.getDayOfWeek().getValue();
        }
        if (cycle == MONTHLY)
        {
            index = day.getDayOfMonth();
        }
        if (cycle != DAILY && slots.containsKey(0))
        {
            int reference = cycle == WEEKLY ? anchor.getDayOfWeek().getValue()
                : Math.min(anchor.getDayOfMonth(), day.lengthOfMonth());
            if (reference != index)
            {
                return List.of();
            }
            index = 0;
        }
        TreeSet<LocalTime> result = slots.get(index);
        return result == null ? List.of() : List.copyOf(result);
    }

    @Getter
    @RequiredArgsConstructor
    public static class Day
    {
        private final String date;
        private final List<String> times;
    }

    @Getter
    @RequiredArgsConstructor
    public static class Preview
    {
        private final String referenceDay;
        private final List<Day> days = new ArrayList<>();
        private String next;
        private String error;
    }

    public static Preview preview(LocalDate anchor, LocalDateTime now, Integer cycle, Integer frequency, String expression)
    {
        Preview result = new Preview(anchor.toString());
        CareSchedule schedule;
        try
        {
            schedule = parse(cycle, frequency, expression);
        }
        catch (IllegalArgumentException invalid)
        {
            result.error = invalid.getMessage();
            return result;
        }
        // 明确指定 31 日时，可能需要跨过一个短月。三天展示整日，下次执行只取当前及以后。
        for (int offset = 0; offset <= MAX_NEXT_SLOT_OFFSET_DAYS
                && (offset < PREVIEW_DAYS || result.next == null); offset++)
        {
            LocalDate day = now.toLocalDate().plusDays(offset);
            List<LocalTime> times = schedule.on(anchor, day);
            if (offset < PREVIEW_DAYS)
            {
                result.days.add(new Day(day.toString(), times.stream().map(LocalTime::toString).collect(Collectors.toList())));
            }
            for (LocalTime time : times)
            {
                if (result.next == null && !day.atTime(time).isBefore(now))
                {
                    result.next = day + " " + time;
                }
            }
        }
        return result;
    }
}
