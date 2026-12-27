package com.zzyl.oss;

import java.io.BufferedInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLConnection;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.common.utils.file.AttachmentPaths;
import com.zzyl.common.utils.file.FileUploadUtils;
import com.zzyl.common.utils.file.MimeTypeUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * 按业务类型校验附件，上传时选择可用存储，读取时沿用原路径中的存储类型。
 *
 * @author zzyl
 */
@Service
public class AttachmentStorage
{
    public static final String INVALID_UPLOAD = "请选择文件并指定有效的业务类型";
    public static final String IMAGE_MISMATCH = "图片内容和格式不匹配";

    private static final String LOCAL_STORAGE = "local";
    private static final String OSS_STORAGE = "oss";
    private static final String IMAGE_MIME_PREFIX = "image/";
    private static final String[] IMAGES = {"png", "jpg", "jpeg"};
    private static final String[] CONTRACTS = {"pdf", "jpg", "jpeg", "png", "doc", "docx"};
    private final AliyunOssClient oss;
    private final Path root;

    public AttachmentStorage(ObjectProvider<AliyunOssClient> provider,
            @Value("${ZZYL_ATTACH_DIR:${user.dir}/.local/attachments}") String directory)
    {
        this.oss = provider.getIfAvailable();
        this.root = Path.of(directory);
    }

    public String save(String category, MultipartFile file) throws Exception
    {
        if (!AttachmentPaths.isCategory(category) || file == null || file.isEmpty())
        {
            throw new ServiceException(INVALID_UPLOAD);
        }
        String[] allowed = "common".equals(category) ? MimeTypeUtils.DEFAULT_ALLOWED_EXTENSION
                : "health-report".equals(category) ? new String[] {"pdf"}
                : "contract".equals(category) ? CONTRACTS : IMAGES;
        FileUploadUtils.assertAllowed(file, allowed);
        String extension = FileUploadUtils.getExtension(file).toLowerCase(Locale.ROOT);
        String key = AttachmentPaths.newKey(category, extension);
        try (InputStream in = new BufferedInputStream(file.getInputStream()))
        {
            String mime = contentType(key);
            if (mime.startsWith(IMAGE_MIME_PREFIX) && !mime.equals(URLConnection.guessContentTypeFromStream(in)))
            {
                throw new ServiceException(IMAGE_MISMATCH);
            }
            if (oss != null)
            {
                oss.upload(key, in, file.getSize(), mime);
                return AttachmentPaths.ROOT + OSS_STORAGE + "/" + key;
            }
            Path destination = root.resolve(key);
            Files.createDirectories(destination.getParent());
            Files.copy(in, destination);
            return AttachmentPaths.ROOT + LOCAL_STORAGE + "/" + key;
        }
    }

    /** 本地护理项目可在同目录配套存放同名 JPG 详情图。 */
    public String projectDetailImage(String path)
    {
        String local = AttachmentPaths.ROOT + LOCAL_STORAGE + "/";
        if (!path.startsWith(local) || !path.matches(AttachmentPaths.PROJECT))
        {
            return path;
        }
        String photo = path.substring(0, path.lastIndexOf('.')) + ".jpg";
        Path file = root.resolve(photo.substring(local.length()));
        return Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) ? photo : path;
    }

    public void read(String storage, String key, OutputStream output) throws Exception
    {
        if (!AttachmentPaths.isKey(key))
        {
            throw new IllegalArgumentException("附件路径无效");
        }
        if (LOCAL_STORAGE.equals(storage))
        {
            Files.copy(root.resolve(key), output);
        }
        else if (OSS_STORAGE.equals(storage) && oss != null)
        {
            oss.download(key, output);
        }
        else
        {
            throw new ServiceException("附件存储不可用");
        }
    }

    public static String contentType(String key)
    {
        String type = URLConnection.guessContentTypeFromName(key);
        return type != null && Set.of("image/jpeg", "image/png", "image/gif", "application/pdf").contains(type)
                ? type : "application/octet-stream";
    }
}
