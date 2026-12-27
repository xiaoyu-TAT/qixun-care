package com.zzyl.common.utils.file;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Set;
import java.util.UUID;

/**
 * 数据库存相对路径。服务器端生成每个目录和文件名，附件不使用原始文件名。
 *
 * @author zzyl
 */
public final class AttachmentPaths
{
    public static final String ROOT = "/common/attachments/";
    public static final String FILE = "[0-9]{4}/(?:0[1-9]|1[0-2])/[0-9a-f]{32}[.]";
    public static final String IMAGE = FILE + "(?:png|jpg|jpeg)";
    public static final String PREFIX = ROOT + "(?:local|oss)/";
    public static final String PROJECT = PREFIX + "nursing-project/" + IMAGE;
    public static final String ROOM = PREFIX + "room-type/" + IMAGE;
    public static final String PHOTO = PREFIX + "elder-photo/" + IMAGE;
    public static final String HEALTH_REPORT = PREFIX + "health-report/" + FILE + "pdf";
    public static final String IDENTITY = PREFIX + "identity/" + IMAGE;
    public static final String CONTRACT = PREFIX + "contract/" + FILE + "(?:pdf|jpg|jpeg|png|docx?)";
    public static final String LEGACY_IMAGE = "/profile/upload/(?:[0-9]+/)*[^/,?#\\\\]+[.](?i:png|jpg|jpeg)";
    private static final String EXTENSION_PATTERN = "[a-z0-9]{1,8}";
    private static final Set<String> CATEGORIES = Set.of("nursing-project", "room-type", "elder-photo",
            "identity", "contract", "invoice", "health-report", "common");
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("yyyy/MM");

    private AttachmentPaths() {}

    public static boolean isCategory(String category)
    {
        return CATEGORIES.contains(category);
    }

    public static boolean isKey(String key)
    {
        int slash = key.indexOf('/');
        return slash > 0 && isCategory(key.substring(0, slash))
                && key.substring(slash + 1).matches(FILE + EXTENSION_PATTERN);
    }

    public static String newKey(String category, String extension)
    {
        if (!isCategory(category) || !extension.matches(EXTENSION_PATTERN))
        {
            throw new IllegalArgumentException("文件目录或格式不正确");
        }
        return category + "/" + MONTH.format(LocalDate.now()) + "/"
                + UUID.randomUUID().toString().replace("-", "") + "." + extension;
    }
}
