package com.zzyl.nursing.iot;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/**
 * 将设备上报的带时区时间转换为上海本地时间。
 *
 * @author zzyl
 */
public final class IotTime
{
    public static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter COMPACT = DateTimeFormatter.ofPattern("uuuuMMdd'T'HHmmssX")
        .withResolverStyle(java.time.format.ResolverStyle.STRICT);

    private IotTime() {}

    public static LocalDateTime local(String time)
    {
        OffsetDateTime value;
        try
        {
            value = OffsetDateTime.parse(time, COMPACT);
        }
        catch (DateTimeParseException e)
        {
            value = OffsetDateTime.parse(time);
        }
        return value.atZoneSameInstant(ZONE).toLocalDateTime();
    }
}
