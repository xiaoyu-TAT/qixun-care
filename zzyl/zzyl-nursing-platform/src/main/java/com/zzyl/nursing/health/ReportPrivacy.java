package com.zzyl.nursing.health;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 降低常见标识进入临时缓存和模型的风险，不能替代上传前的人工脱敏。
 *
 * @author zzyl
 */
public final class ReportPrivacy
{
    private static final String DIGIT = "[0-9０-９]";
    private static final Pattern LABEL = Pattern.compile(
            "(?:姓\\h*名|家属姓名|联系方式|联系电话|联系地址|联系人|联系\\h+家属|家庭住址|现住址|地址|住址|工作单位"
            + "|身份证(?:号码?)?|证件号码?|(?:家庭|家属|紧急)?电话|手机号?|病案号|住院号|门诊号|医保号|体检号|电子邮箱)"
            + "\\h*[:：]?\\h*[^\\r\\n;；]*");
    private static final Pattern NUMBER = Pattern.compile(
            "(?:" + DIGIT + "[-\\h]?){17}[0-9０-９XxＸｘ]|" + DIGIT + "{7,}+|"
            + "(?:" + DIGIT + "[-\\h]?){10}" + DIGIT);
    private static final Pattern EMAIL = Pattern.compile("[\\w.+%-]{1,128}@[\\w.-]{1,253}");

    private ReportPrivacy() {}

    public static String beforeCache(String text, String card)
    {
        String cleaned = text.replace(card, "***").replace(card.toLowerCase(Locale.ROOT), "***");
        cleaned = LABEL.matcher(cleaned).replaceAll("***");
        cleaned = EMAIL.matcher(cleaned).replaceAll("***");
        return NUMBER.matcher(cleaned).replaceAll("***");
    }

    public static String forModel(String text, String name, String card)
    {
        // 同时兼容升级前仍在有效期内的临时报告。
        String cleaned = beforeCache(text, card);
        String[] chars = name.strip().codePoints().mapToObj(c -> Pattern.quote(Character.toString(c)))
                .toArray(String[]::new);
        return chars.length == 0 ? cleaned : cleaned.replaceAll(String.join("\\h*", chars), "***");
    }
}
