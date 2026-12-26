package com.zzyl.nursing.care;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/** 仅展开可确定的时点，不按频次推测间隔。 */
final class CareSchedule
{
    private CareSchedule() {}

    static List<LocalTime> times(LocalDate anchor, LocalDate day, int cycle, int frequency, String expression)
    {
        if (cycle < 0 || cycle > 2 || frequency < 1 || expression == null) throw invalid();
        Map<Integer, TreeSet<LocalTime>> schedule = new HashMap<>();
        int count = 0;
        for (String part : expression.split("[,，、;；]", -1))
        {
            String[] fields = part.strip().split("@", -1);
            if (fields.length > 2 || (cycle == 0 && fields.length == 2)) throw invalid();
            String time = fields[fields.length - 1].strip();
            if (!time.matches("(?:[01]?[0-9]|2[0-3]):[0-5][0-9](?::[0-5][0-9])?")) throw invalid();
            LocalTime value = LocalTime.parse(time.indexOf(':') == 1 ? "0" + time : time);
            if (fields.length == 1)
            {
                // 原有单时点周/月计划以入住日为基准。月末入住时，短月取当月最后一天。
                if (cycle != 0 && frequency != 1) throw invalid();
                int date = cycle == 2 ? Math.min(anchor.getDayOfMonth(), day.lengthOfMonth()) : index(cycle, anchor);
                add(schedule, date, value);
                count++;
                continue;
            }
            for (String token : fields[0].split("/", -1))
            {
                if (!token.matches("[0-9]{1,2}")) throw invalid();
                int date = Integer.parseInt(token);
                if (date < 1 || date > (cycle == 1 ? 7 : 31)) throw invalid();
                add(schedule, date, value);
                count++;
            }
        }
        if (count != frequency) throw invalid();
        TreeSet<LocalTime> result = schedule.get(index(cycle, day));
        return result == null ? List.of() : List.copyOf(result);
    }

    private static void add(Map<Integer, TreeSet<LocalTime>> slots, int date, LocalTime time)
    {
        if (!slots.computeIfAbsent(date, unused -> new TreeSet<>()).add(time)) throw invalid();
    }

    private static int index(int cycle, LocalDate date)
    {
        if (cycle == 1) return date.getDayOfWeek().getValue();
        if (cycle == 2) return date.getDayOfMonth();
        return 0;
    }

    private static IllegalArgumentException invalid()
    {
        return new IllegalArgumentException("请在护理计划中逐项核对执行日期、时间和频次。");
    }
}
