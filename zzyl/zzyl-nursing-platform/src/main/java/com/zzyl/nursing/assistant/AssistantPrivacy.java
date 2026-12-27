package com.zzyl.nursing.assistant;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.List;

public final class AssistantPrivacy
{
    private static final Pattern CONTACT = Pattern.compile(
        "(?:[0-9０-９][\\s‐‑–—-]?){11}|[\\w.+%-]+@[\\w.-]+|https?://|/common/attachments/",
        Pattern.CASE_INSENSITIVE);

    private AssistantPrivacy() {}

    public static boolean hasContact(String question)
    {
        return CONTACT.matcher(question).find();
    }

    public static Map<String, Object> mask(Map<String, Object> row)
    {
        var result = new HashMap<>(row);
        for (String key : List.of("name", "elderName", "visitorName"))
        {
            if (result.get(key) instanceof String)
            {
                String name = result.get(key).toString().strip();
                result.put(key, name.codePointCount(0, name.length()) < 2 ? "*"
                        : name.substring(0, name.offsetByCodePoints(0, 1)) + "**");
            }
        }
        return result;
    }

    public static List<Map<String, Object>> take(List<Map<String, Object>> rows, int limit)
    {
        return rows.stream().limit(limit).map(AssistantPrivacy::mask).collect(Collectors.toList());
    }
}
