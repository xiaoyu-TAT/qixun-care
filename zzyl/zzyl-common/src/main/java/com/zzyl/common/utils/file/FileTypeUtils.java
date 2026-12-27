package com.zzyl.common.utils.file;

import java.io.File;
import org.apache.commons.lang3.StringUtils;

/**
 * 文件类型工具类
 *
 * @author zzyl
 */
public class FileTypeUtils
{
    public static final String PNG_EXTENSION = "PNG";

    private static final String GIF_87A_HEADER = "GIF87a";
    private static final String GIF_89A_HEADER = "GIF89a";
    private static final String JFIF_MARKER = "JFIF";
    private static final int JFIF_OFFSET = 6;
    private static final String BMP_HEADER = "BM";
    private static final String PNG_MARKER = "PNG";
    private static final int PNG_MARKER_OFFSET = 1;
    private static final String JPG_EXTENSION = "JPG";

    /**
     * 获取文件类型
     * <p>
     * 例如: ruoyi.txt, 返回: txt
     * 
     * @param file 文件名
     * @return 后缀（不含".")
     */
    public static String getFileType(File file)
    {
        if (null == file)
        {
            return StringUtils.EMPTY;
        }
        return getFileType(file.getName());
    }

    /**
     * 获取文件类型
     * <p>
     * 例如: ruoyi.txt, 返回: txt
     *
     * @param fileName 文件名
     * @return 后缀（不含".")
     */
    public static String getFileType(String fileName)
    {
        int separatorIndex = fileName.lastIndexOf(".");
        if (separatorIndex < 0)
        {
            return "";
        }
        return fileName.substring(separatorIndex + 1).toLowerCase();
    }

    /**
     * 获取文件类型
     * 
     * @param photoByte 文件字节码
     * @return 后缀（不含".")
     */
    public static String getFileExtendName(byte[] photoByte)
    {
        if (matchesSignature(photoByte, 0, GIF_87A_HEADER) || matchesSignature(photoByte, 0, GIF_89A_HEADER))
        {
            return "GIF";
        }
        if (matchesSignature(photoByte, JFIF_OFFSET, JFIF_MARKER))
        {
            return JPG_EXTENSION;
        }
        if (matchesSignature(photoByte, 0, BMP_HEADER))
        {
            return "BMP";
        }
        if (matchesSignature(photoByte, PNG_MARKER_OFFSET, PNG_MARKER))
        {
            return PNG_EXTENSION;
        }
        return JPG_EXTENSION;
    }

    private static boolean matchesSignature(byte[] data, int offset, String signature)
    {
        // 文件头使用 ASCII 标识，逐字节比较，遇到不匹配的字节就停止。
        for (int i = 0; i < signature.length(); i++)
        {
            if (data[offset + i] != signature.charAt(i))
            {
                return false;
            }
        }
        return true;
    }
}