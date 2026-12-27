package com.zzyl.common.utils;

import java.nio.charset.StandardCharsets;
import com.zzyl.common.utils.file.FileTypeUtils;
import com.zzyl.common.utils.file.FileUtils;
import com.zzyl.common.utils.poi.ExcelUtil;
import org.apache.poi.ss.usermodel.Workbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 核对文件存储与表格图片识别共用的文件头规则。
 *
 * @author zzyl
 */
class FileTypeUtilsTest
{
    @ParameterizedTest
    @CsvSource({"GIF87a,GIF,gif", "GIF89aJFIF,GIF,gif", "BMxxxxJFIF,JPG,jpg",
            "BMxxxxxxxx,BMP,bmp", "xPNGxxxxxx,PNG,png", "xxxxxxxxxx,JPG,jpg"})
    void keepsSignaturePriorityAndExtensionCase(String header, String display, String stored)
    {
        byte[] data = header.getBytes(StandardCharsets.US_ASCII);
        assertEquals(display, FileTypeUtils.getFileExtendName(data));
        assertEquals(stored, FileUtils.getFileExtendName(data));
        int pictureType = "PNG".equals(display) ? Workbook.PICTURE_TYPE_PNG : Workbook.PICTURE_TYPE_JPEG;
        assertEquals(pictureType, new ExcelUtil<>(Object.class).getImageType(data));
    }

    @Test
    void checksDownloadPathAndExtension()
    {
        assertTrue(FileUtils.checkAllowDownload("表格.XLSX"));
        assertFalse(FileUtils.checkAllowDownload("../表格.xlsx"));
        assertFalse(FileUtils.checkAllowDownload("表格.unknown"));
    }

    @ParameterizedTest
    @CsvSource({"MSIE,a b.xlsx", "Firefox,a b.xlsx", "Chrome,a+b.xlsx", "Safari,a+b.xlsx"})
    void keepsBrowserSpecificSpaceEncoding(String agent, String filename) throws Exception
    {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("User-Agent", agent);
        assertEquals(filename, FileUtils.setFileDownloadHeader(request, "a b.xlsx"));
    }
}
