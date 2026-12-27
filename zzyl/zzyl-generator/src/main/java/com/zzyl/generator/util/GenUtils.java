package com.zzyl.generator.util;

import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.apache.commons.lang3.RegExUtils;
import com.zzyl.common.constant.GenConstants;
import com.zzyl.common.utils.StringUtils;
import com.zzyl.generator.config.GenConfig;
import com.zzyl.generator.domain.GenTable;
import com.zzyl.generator.domain.GenTableColumn;

/**
 * 代码生成器 工具类
 * 
 * @author ruoyi
 */
public class GenUtils
{
    private static final Map<String, String> DATE_OR_TIME_TYPES = Map.of(
            "date", GenConstants.TYPE_LOCAL_DATE, "time", GenConstants.TYPE_LOCAL_TIME);
    private static final Set<String> MYSQL_INT_ALIASES = Set.of("int", "integer");
    private static final Set<String> MYSQL_SMALL_INTEGER_TYPES = Set.of("tinyint", "smallint", "mediumint");
    private static final String MYSQL_BIGINT = "bigint";
    private static final String MYSQL_UNSIGNED = "unsigned";
    private static final String TYPE_ARGUMENTS_START = "(";
    private static final String TYPE_ARGUMENTS_END = ")";
    private static final int PRECISION_AND_SCALE_COUNT = 2;
    private static final int MAX_INTEGER_PRECISION = 10;
    private static final int TEXTAREA_MIN_LENGTH = 500;

    private static final String NAME_SUFFIX = "name";
    private static final String STATUS_SUFFIX = "status";
    private static final String TYPE_SUFFIX = "type";
    private static final String SEX_SUFFIX = "sex";
    private static final String IMAGE_SUFFIX = "image";
    private static final String FILE_SUFFIX = "file";
    private static final String CONTENT_SUFFIX = "content";

    /**
     * 初始化表信息
     */
    public static void initTable(GenTable genTable, String operName)
    {
        genTable.setClassName(convertClassName(genTable.getTableName()));
        genTable.setPackageName(GenConfig.getPackageName());
        genTable.setModuleName(getModuleName(GenConfig.getPackageName()));
        genTable.setBusinessName(getBusinessName(genTable.getTableName()));
        genTable.setFunctionName(replaceText(genTable.getTableComment()));
        genTable.setFunctionAuthor(GenConfig.getAuthor());
        genTable.setCreateBy(operName);
    }

    /**
     * 初始化列属性字段
     */
    public static void initColumnField(GenTableColumn column, GenTable table)
    {
        String dataType = getDbType(column.getColumnType());
        String columnName = column.getColumnName();
        column.setTableId(table.getTableId());
        column.setCreateBy(table.getCreateBy());
        // 设置java字段名
        column.setJavaField(StringUtils.toCamelCase(columnName));
        initColumnType(column, dataType);
        initColumnUsage(column, columnName);
        applyColumnNameConventions(column, columnName);
    }

    private static void initColumnType(GenTableColumn column, String dataType)
    {
        String columnType = column.getColumnType();
        // 设置默认类型
        column.setJavaType(GenConstants.TYPE_STRING);
        column.setQueryType(GenConstants.QUERY_EQ);

        boolean text = arraysContains(GenConstants.COLUMNTYPE_TEXT, dataType);
        if (text || arraysContains(GenConstants.COLUMNTYPE_STR, dataType))
        {
            // 文本类型或字符串长度达到 500 时设置为文本域。
            boolean multiline = getColumnLength(columnType) >= TEXTAREA_MIN_LENGTH || text;
            column.setHtmlType(multiline ? GenConstants.HTML_TEXTAREA : GenConstants.HTML_INPUT);
        }
        else if (arraysContains(GenConstants.COLUMNTYPE_TIME, dataType))
        {
            column.setJavaType(DATE_OR_TIME_TYPES.getOrDefault(dataType, GenConstants.TYPE_LOCAL_DATE_TIME));
            column.setHtmlType(GenConstants.HTML_DATETIME);
        }
        else if (arraysContains(GenConstants.COLUMNTYPE_NUMBER, dataType))
        {
            column.setHtmlType(GenConstants.HTML_INPUT);
            column.setJavaType(numericJavaType(dataType, columnType));
        }
    }

    private static String numericJavaType(String dataType, String columnType)
    {
        // 整数显示宽度不决定存储范围，MySQL 8 还可能省略宽度。
        if (MYSQL_INT_ALIASES.contains(dataType))
        {
            // INT UNSIGNED 的上限为 4294967295，超出 Java Integer 范围。
            return StringUtils.containsIgnoreCase(columnType, MYSQL_UNSIGNED)
                    ? GenConstants.TYPE_LONG : GenConstants.TYPE_INTEGER;
        }
        if (MYSQL_SMALL_INTEGER_TYPES.contains(dataType))
        {
            return GenConstants.TYPE_INTEGER;
        }
        if (MYSQL_BIGINT.equals(dataType))
        {
            return GenConstants.TYPE_LONG;
        }

        String arguments = StringUtils.substringBetween(columnType, TYPE_ARGUMENTS_START, TYPE_ARGUMENTS_END);
        String[] precision = StringUtils.split(arguments, ",");
        if (precision != null && precision.length == PRECISION_AND_SCALE_COUNT
                && Integer.parseInt(precision[1].trim()) > 0)
        {
            return GenConstants.TYPE_BIGDECIMAL;
        }
        // 只声明精度且不超过 10 位时沿用整型映射。
        if (precision != null && precision.length == 1 && Integer.parseInt(precision[0]) <= MAX_INTEGER_PRECISION)
        {
            return GenConstants.TYPE_INTEGER;
        }
        // 其他数值类型沿用长整型映射。
        return GenConstants.TYPE_LONG;
    }

    private static void initColumnUsage(GenTableColumn column, String columnName)
    {
        // 插入字段（默认所有字段都需要插入）
        column.setIsInsert(GenConstants.REQUIRE);

        // 编辑字段
        if (!arraysContains(GenConstants.COLUMNNAME_NOT_EDIT, columnName) && !column.isPk())
        {
            column.setIsEdit(GenConstants.REQUIRE);
        }
        // 列表字段
        if (!arraysContains(GenConstants.COLUMNNAME_NOT_LIST, columnName) && !column.isPk())
        {
            column.setIsList(GenConstants.REQUIRE);
        }
        // 查询字段
        if (!arraysContains(GenConstants.COLUMNNAME_NOT_QUERY, columnName) && !column.isPk())
        {
            column.setIsQuery(GenConstants.REQUIRE);
        }
    }

    private static void applyColumnNameConventions(GenTableColumn column, String columnName)
    {
        // 查询字段类型
        if (StringUtils.endsWithIgnoreCase(columnName, NAME_SUFFIX))
        {
            column.setQueryType(GenConstants.QUERY_LIKE);
        }
        // 状态字段设置单选框
        if (StringUtils.endsWithIgnoreCase(columnName, STATUS_SUFFIX))
        {
            column.setHtmlType(GenConstants.HTML_RADIO);
        }
        // 类型&性别字段设置下拉框
        else if (StringUtils.endsWithIgnoreCase(columnName, TYPE_SUFFIX)
                || StringUtils.endsWithIgnoreCase(columnName, SEX_SUFFIX))
        {
            column.setHtmlType(GenConstants.HTML_SELECT);
        }
        // 图片字段设置图片上传控件
        else if (StringUtils.endsWithIgnoreCase(columnName, IMAGE_SUFFIX))
        {
            column.setHtmlType(GenConstants.HTML_IMAGE_UPLOAD);
        }
        // 文件字段设置文件上传控件
        else if (StringUtils.endsWithIgnoreCase(columnName, FILE_SUFFIX))
        {
            column.setHtmlType(GenConstants.HTML_FILE_UPLOAD);
        }
        // 内容字段设置富文本控件
        else if (StringUtils.endsWithIgnoreCase(columnName, CONTENT_SUFFIX))
        {
            column.setHtmlType(GenConstants.HTML_EDITOR);
        }
    }

    /**
     * 校验数组是否包含指定值
     * 
     * @param arr 数组
     * @param targetValue 值
     * @return 是否包含
     */
    public static boolean arraysContains(String[] arr, String targetValue)
    {
        return Arrays.asList(arr).contains(targetValue);
    }

    /**
     * 获取模块名
     * 
     * @param packageName 包名
     * @return 模块名
     */
    public static String getModuleName(String packageName)
    {
        int lastIndex = packageName.lastIndexOf(".");
        int nameLength = packageName.length();
        return StringUtils.substring(packageName, lastIndex + 1, nameLength);
    }

    /**
     * 获取业务名
     * 
     * @param tableName 表名
     * @return 业务名
     */
    public static String getBusinessName(String tableName)
    {
        int lastIndex = tableName.lastIndexOf("_");
        int nameLength = tableName.length();
        return StringUtils.substring(tableName, lastIndex + 1, nameLength);
    }

    /**
     * 表名转换成Java类名
     * 
     * @param tableName 表名称
     * @return 类名
     */
    public static String convertClassName(String tableName)
    {
        boolean autoRemovePre = GenConfig.getAutoRemovePre();
        String tablePrefix = GenConfig.getTablePrefix();
        if (autoRemovePre && StringUtils.isNotEmpty(tablePrefix))
        {
            String[] searchList = StringUtils.split(tablePrefix, ",");
            tableName = replaceFirst(tableName, searchList);
        }
        return StringUtils.convertToCamelCase(tableName);
    }

    /**
     * 批量替换前缀
     * 
     * @param replacementm 替换值
     * @param searchList 替换列表
     * @return
     */
    public static String replaceFirst(String replacementm, String[] searchList)
    {
        String text = replacementm;
        for (String searchString : searchList)
        {
            if (replacementm.startsWith(searchString))
            {
                text = replacementm.replaceFirst(searchString, "");
                break;
            }
        }
        return text;
    }

    /**
     * 关键字替换
     * 
     * @param text 需要被替换的名字
     * @return 替换后的名字
     */
    public static String replaceText(String text)
    {
        return RegExUtils.replaceAll(text, "(?:表|若依)", "");
    }

    /**
     * 获取数据库类型字段
     * 
     * @param columnType 列类型
     * @return 截取后的列类型
     */
    public static String getDbType(String columnType)
    {
        String type = StringUtils.substringBefore(columnType.trim(), TYPE_ARGUMENTS_START);
        return StringUtils.substringBefore(type, " ").toLowerCase(Locale.ROOT);
    }

    /**
     * 获取字段长度
     * 
     * @param columnType 列类型
     * @return 截取后的列类型
     */
    public static Integer getColumnLength(String columnType)
    {
        if (StringUtils.indexOf(columnType, TYPE_ARGUMENTS_START) > 0)
        {
            String length = StringUtils.substringBetween(columnType, TYPE_ARGUMENTS_START, TYPE_ARGUMENTS_END);
            return Integer.valueOf(length);
        }
        else
        {
            return 0;
        }
    }
}
