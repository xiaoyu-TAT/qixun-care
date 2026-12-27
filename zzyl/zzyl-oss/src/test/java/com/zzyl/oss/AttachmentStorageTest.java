package com.zzyl.oss;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.common.utils.file.AttachmentPaths;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.mock.web.MockMultipartFile;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AttachmentStorageTest
{
    @TempDir
    Path directory;

    // 只需要 PNG 文件头来验证内容类型和存储过程。
    private final byte[] data = {(byte) 137, 80, 78, 71, 13, 10, 26, 10, 0, 0, 0, 0};

    private MockMultipartFile image()
    {
        return new MockMultipartFile("file", "example.PNG", "image/png", data);
    }

    @SuppressWarnings("unchecked")
    private AttachmentStorage storage(AliyunOssClient client)
    {
        ObjectProvider<AliyunOssClient> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(client);
        return new AttachmentStorage(provider, directory.toString());
    }

    @Test
    void preservesOssBeanNamesAndEnableSwitch()
    {
        // 只检查组件注册，不创建 SDK 客户端或读取凭据。
        for (boolean enabled : new boolean[] {false, true})
        {
            try (var context = new AnnotationConfigApplicationContext())
            {
                context.getEnvironment().getPropertySources().addFirst(
                        new MapPropertySource("test", Map.of("aliyun.oss.enabled", enabled)));
                context.register(AliyunOssSettings.class, AliyunOssClient.class);
                assertTrue(context.containsBeanDefinition("aliyunOSSProperties"));
                assertEquals(enabled, context.containsBeanDefinition("aliyunOSSOperator"));
            }
        }
    }

    @Test
    void localFilesRemainReadableAfterSwitchingToOss() throws Exception
    {
        String path = storage(null).save("identity", image());
        assertTrue(path.matches(AttachmentPaths.IDENTITY));
        assertFalse(path.contains("example"));
        assertNotEquals(path, storage(null).save("identity", image()));
        AliyunOssClient oss = mock(AliyunOssClient.class);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        storage(oss).read("local", path.substring((AttachmentPaths.ROOT + "local/").length()), out);
        assertArrayEquals(data, out.toByteArray());
        verifyNoInteractions(oss);
    }

    @Test
    void detailImageOnlyUsesMatchingLocalProjectPhoto() throws Exception
    {
        AttachmentStorage store = storage(null);
        String path = store.save("nursing-project", image());
        assertEquals(path, store.projectDetailImage(path));
        String photo = path.replace(".png", ".jpg");
        Files.createFile(directory.resolve(photo.substring((AttachmentPaths.ROOT + "local/").length())));
        assertEquals(photo, store.projectDetailImage(path));
        String cloud = path.replace("/local/", "/oss/");
        assertEquals(cloud, store.projectDetailImage(cloud));
        String other = path.replace("nursing-project", "identity");
        assertEquals(other, store.projectDetailImage(other));
    }

    @Test
    void ossKeySeparatesBusinessCategories() throws Exception
    {
        AliyunOssClient oss = mock(AliyunOssClient.class);
        String path = storage(oss).save("nursing-project", image());
        assertTrue(path.matches(AttachmentPaths.PROJECT));
        assertFalse(path.matches(AttachmentPaths.IDENTITY));
        String key = path.substring((AttachmentPaths.ROOT + "oss/").length());
        verify(oss).upload(eq(key), any(InputStream.class), eq((long) data.length), eq("image/png"));
    }

    @Test
    void rejectsUnknownCategoriesNonImagesAndInvalidKeys()
    {
        AttachmentStorage store = storage(null);
        assertThrows(ServiceException.class, () -> store.save("other", image()));
        assertThrows(ServiceException.class, () -> store.save("elder-photo",
                new MockMultipartFile("file", "text.jpg", "image/jpeg", new byte[]{1})));
        assertFalse(AttachmentPaths.isKey("identity/2026/02/photo.png"));
        assertFalse(AttachmentPaths.isKey("private/2026/02/1234567890abcdef1234567890abcdef.png"));
        assertThrows(IllegalArgumentException.class, () -> store.read("local", "missing", new ByteArrayOutputStream()));
    }
}
