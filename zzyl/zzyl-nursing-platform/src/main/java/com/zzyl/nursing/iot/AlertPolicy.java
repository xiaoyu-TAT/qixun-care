package com.zzyl.nursing.iot;

import com.zzyl.common.exception.ServiceException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Set;

public final class AlertPolicy
{
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final Set<String> OPERATORS = Set.of(">", ">=", "<", "<=", "=", "!=");

    private AlertPolicy() {}

    public static void validate(AlertRule rule)
    {
        if ("==".equals(rule.getOperator())) rule.setOperator("=");
        if (!OPERATORS.contains(rule.getOperator())) throw new ServiceException("请重新选择报警比较符。");
        rule.setAlertEffectivePeriod(period(rule.getAlertEffectivePeriod()));
    }

    static String period(String input)
    {
        String[] parts = input.trim().split("~", -1);
        if (parts.length == 2)
        {
            try
            {
                return LocalTime.parse(parts[0].trim()).format(CLOCK) + "~" + LocalTime.parse(parts[1].trim()).format(CLOCK);
            }
            catch (DateTimeParseException ignored)
            {
                // 统一向表单提示可用格式。
            }
        }
        throw new ServiceException("请选择有效的生效时段，例如 08:00:00~20:00:00。");
    }

    public static boolean inPeriod(AlertRule rule, LocalDateTime event)
    {
        String range = period(rule.getAlertEffectivePeriod());
        LocalTime start = LocalTime.parse(range.substring(0, 8));
        LocalTime end = LocalTime.parse(range.substring(9));
        LocalTime at = event.toLocalTime().withNano(0);
        if (start.isAfter(end)) return !at.isBefore(start) || !at.isAfter(end);
        return !at.isBefore(start) && !at.isAfter(end);
    }

    public static boolean matches(AlertRule rule, String value)
    {
        int compare;
        try
        {
            BigDecimal number = "true".equalsIgnoreCase(value) ? BigDecimal.ONE
                : "false".equalsIgnoreCase(value) ? BigDecimal.ZERO : new BigDecimal(value);
            compare = number.compareTo(rule.getValue());
        }
        catch (NumberFormatException e)
        {
            return false;
        }
        switch (rule.getOperator())
        {
            case ">": return compare > 0;
            case ">=": return compare >= 0;
            case "<": return compare < 0;
            case "<=": return compare <= 0;
            case "=": return compare == 0;
            case "!=": return compare != 0;
            default: throw new ServiceException("请重新选择报警比较符。");
        }
    }

    // 缺测会打断连续周期。重复执行同一分钟的任务不多计一次。
    static int count(String state, long minute)
    {
        if (state == null) return 1;
        String[] fields = state.split(":");
        if (fields.length != 2) return 1;
        try
        {
            long previous = Long.parseLong(fields[0]);
            int count = Integer.parseInt(fields[1]);
            if (previous == minute) return count;
            if (previous + 1 == minute) return count + 1;
        }
        catch (NumberFormatException ignored)
        {
            // 旧缓存无效时从本次上报重新计数。
        }
        return 1;
    }
}
