package com.zzyl.web.controller.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import com.zzyl.common.config.RuoYiConfig;
import com.zzyl.common.core.domain.AjaxResult;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.common.utils.file.FileUploadUtils;
import com.zzyl.framework.config.ServerConfig;
import com.zzyl.oss.AttachmentStorage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

@ExtendWith(MockitoExtension.class)
class CommonControllerUploadTest
{
    private static final String UPLOAD_FAILED = "文件上传失败，请稍后重试。若问题持续，请联系管理员。";
    private static final String UNSUPPORTED = "文件格式不支持，请重新选择文件。";
    private static final String CATEGORY = "common";
    private static final String SOURCE = "sample.txt";
    private static final String SITE = "https://example.test";
    private final String originalProfile = RuoYiConfig.getProfile();
    private final String originalBaseDir = FileUploadUtils.getDefaultBaseDir();
    @InjectMocks private CommonController controller;
    @Mock private AttachmentStorage attachments;
    @Mock private ServerConfig serverConfig;

    @BeforeEach
    void isolateUploads(@TempDir Path directory)
    {
        new RuoYiConfig().setProfile(directory.toString());
    }

    @AfterEach
    void restoreUploadPaths()
    {
        new RuoYiConfig().setProfile(originalProfile);
        FileUploadUtils.setDefaultBaseDir(originalBaseDir);
    }

    @ParameterizedTest
    @ValueSource(strings = {"请选择文件并指定有效的业务类型", "图片内容和格式不匹配"})
    void keepsKnownAttachmentValidationMessages(String message) throws Exception
    {
        MultipartFile file = sample(SOURCE);
        when(attachments.save(CATEGORY, file)).thenThrow(new ServiceException(message).setDetailMessage("storage-detail"));
        assertEquals(AjaxResult.error(message), controller.uploadFile(file, CATEGORY));
    }

    @Test
    void hidesUnexpectedStorageMessages() throws Exception
    {
        MultipartFile file = sample(SOURCE);
        when(attachments.save(CATEGORY, file)).thenThrow(new ServiceException("storage-detail"))
                .thenThrow(new IOException("disk-detail"));
        assertEquals(AjaxResult.error(UPLOAD_FAILED), controller.uploadFile(file, CATEGORY));
        assertEquals(AjaxResult.error(UPLOAD_FAILED), controller.uploadFile(file, CATEGORY));
    }

    @Test
    void hidesBatchWriteFailure() throws Exception
    {
        MultipartFile file = mock(MultipartFile.class);
        when(file.getOriginalFilename()).thenReturn(SOURCE);
        doThrow(new IOException("disk-detail")).when(file).transferTo(any(Path.class));
        assertEquals(AjaxResult.error(UPLOAD_FAILED), controller.uploadFiles(List.of(file)));
    }

    @Test
    void rejectsUnsupportedExtensionsWithoutEchoingFilenames() throws Exception
    {
        MultipartFile file = sample("private-name.unknown");
        assertEquals(AjaxResult.error(UNSUPPORTED), controller.uploadFiles(List.of(file)));
        assertEquals(AjaxResult.error(UNSUPPORTED), controller.uploadFile(file, "editor"));
    }

    @Test
    void reportsFileNameAndSizeLimits() throws Exception
    {
        MultipartFile longName = sample("a".repeat(FileUploadUtils.DEFAULT_FILE_NAME_LENGTH) + ".txt");
        assertEquals(AjaxResult.error("文件名过长，请缩短至 100 个字符以内。"), controller.uploadFiles(List.of(longName)));
        MultipartFile large = mock(MultipartFile.class);
        when(large.getOriginalFilename()).thenReturn(SOURCE);
        when(large.getSize()).thenReturn(FileUploadUtils.DEFAULT_MAX_SIZE + 1);
        assertEquals(AjaxResult.error("文件过大，请压缩后重新上传。"), controller.uploadFiles(List.of(large)));
    }

    @Test
    void singleAndBatchUploadsKeepTheirResponseFields() throws Exception
    {
        MultipartFile first = sample(SOURCE);
        String stored = "/common/attachments/local/common/2026/12/saved.txt";
        when(attachments.save(CATEGORY, first)).thenReturn(stored);
        when(serverConfig.getUrl()).thenReturn(SITE);
        assertEquals(AjaxResult.success().put("fileName", stored).put("url", SITE + stored)
                .put("newFileName", "saved.txt").put("originalFilename", SOURCE), controller.uploadFile(first, CATEGORY));

        AjaxResult batch = controller.uploadFiles(List.of(first, sample("second.txt")));
        assertTrue(batch.isSuccess());
        assertEquals("sample.txt,second.txt", batch.get("originalFilenames"));
        String[] paths = ((String) batch.get("fileNames")).split(",");
        assertEquals(2, paths.length);
        assertEquals(SITE + paths[0] + "," + SITE + paths[1], batch.get("urls"));
        assertEquals(Path.of(paths[0]).getFileName() + "," + Path.of(paths[1]).getFileName(), batch.get("newFileNames"));
    }

    private MultipartFile sample(String name)
    {
        return new MockMultipartFile("file", name, "text/plain", new byte[] {1});
    }
}
