package com.zzyl.web.controller.common;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import com.zzyl.common.core.redis.RedisCache;
import com.zzyl.common.utils.SecurityUtils;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.security.access.AccessDeniedException;
import com.zzyl.framework.web.service.PermissionService;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.common.exception.file.FileNameLengthLimitExceededException;
import com.zzyl.common.exception.file.FileSizeLimitExceededException;
import com.zzyl.common.exception.file.InvalidExtensionException;
import com.zzyl.common.utils.file.AttachmentPaths;
import com.zzyl.common.utils.file.MimeTypeUtils;
import com.zzyl.oss.AttachmentStorage;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import com.zzyl.common.config.RuoYiConfig;
import com.zzyl.common.constant.Constants;
import com.zzyl.common.core.domain.AjaxResult;
import com.zzyl.common.utils.StringUtils;
import com.zzyl.common.utils.file.FileUploadUtils;
import com.zzyl.common.utils.file.FileUtils;
import com.zzyl.framework.config.ServerConfig;

/**
 * 通用请求处理
 * 
 * @author ruoyi
 */
@RestController
@RequestMapping("/common")
public class CommonController
{
    private static final Logger log = LoggerFactory.getLogger(CommonController.class);

    private static final String IDENTITY_CATEGORY = "identity";
    private static final String CONTRACT_CATEGORY = "contract";
    private static final String INVOICE_CATEGORY = "invoice";
    private static final String INVOICE_READ_ONLY_MESSAGE = "入住发票仅支持查看";

    private static final String CHECK_IN_ADD = "nursing:checkIn:add";
    private static final String CHECK_IN_QUERY = "nursing:checkIn:query";
    private static final String CHECK_IN_SENSITIVE = "nursing:checkIn:sensitive";
    private static final String ELDER_PHOTO_READ_PERMISSIONS = CHECK_IN_ADD + Constants.PERMISSION_DELIMETER + CHECK_IN_QUERY;
    private static final String PROJECT_WRITE_PERMISSIONS = "nursing:project:add,nursing:project:edit";
    private static final String PROJECT_READ_PERMISSIONS = PROJECT_WRITE_PERMISSIONS
            + Constants.PERMISSION_DELIMETER + "nursing:project:list,nursing:project:query";
    private static final String ROOM_TYPE_WRITE_PERMISSIONS = "elder:roomType:add,elder:roomType:edit";
    private static final String ROOM_TYPE_READ_PERMISSIONS = ROOM_TYPE_WRITE_PERMISSIONS
            + Constants.PERMISSION_DELIMETER + "elder:roomType:list,elder:roomType:query";

    @Autowired
    private ServerConfig serverConfig;

    @Autowired
    private AttachmentStorage attachments;

    @Autowired
    private PermissionService permissions;

    @Autowired
    private RedisCache cache;

    private static final String FILE_DELIMETER = ",";

    /**
     * 通用下载请求
     * 
     * @param fileName 文件名称
     * @param delete 是否删除
     */
    @GetMapping("/download")
    public void fileDownload(String fileName, Boolean delete, HttpServletResponse response, HttpServletRequest request)
    {
        try
        {
            if (!FileUtils.checkAllowDownload(fileName))
            {
                throw new Exception(StringUtils.format("文件名称({})非法，不允许下载。 ", fileName));
            }
            String realFileName = System.currentTimeMillis() + fileName.substring(fileName.indexOf("_") + 1);
            String filePath = RuoYiConfig.getDownloadPath() + fileName;

            response.setContentType(MediaType.APPLICATION_OCTET_STREAM_VALUE);
            FileUtils.setAttachmentResponseHeader(response, realFileName);
            FileUtils.writeBytes(filePath, response.getOutputStream());
            if (delete)
            {
                FileUtils.deleteFile(filePath);
            }
        }
        catch (Exception e)
        {
            log.error("下载文件失败", e);
        }
    }

    /**
     * 通用上传请求（单个）
     */
    @PostMapping("/upload")
    public AjaxResult uploadFile(MultipartFile file, @RequestParam(defaultValue = "common") String category)
    {
        checkAccess(category, true, null);
        try
        {
            // 富文本中的内嵌图片沿用公开的本地图片路径，业务附件需登录读取。
            String fileName = "editor".equals(category)
                    ? FileUploadUtils.upload(RuoYiConfig.getUploadPath(), file, MimeTypeUtils.IMAGE_EXTENSION)
                    : attachments.save(category, file);
            if (IDENTITY_CATEGORY.equals(category) || CONTRACT_CATEGORY.equals(category))
            {
                // 只登记随机文件引用和上传人，办理期间允许本人预览。
                cache.setCacheObject(previewKey(fileName), true, 30, TimeUnit.MINUTES);
            }
            String url = serverConfig.getUrl() + fileName;
            AjaxResult ajax = AjaxResult.success();
            ajax.put("url", url);
            ajax.put("fileName", fileName);
            ajax.put("newFileName", FileUtils.getName(fileName));
            ajax.put("originalFilename", file.getOriginalFilename());
            return ajax;
        }
        catch (Exception e)
        {
            return uploadFailure(e);
        }
    }

    @GetMapping("/attachments/{storage}/{category}/{year}/{month}/{file}")
    public void attachment(@PathVariable String storage, @PathVariable String category,
            @PathVariable String year, @PathVariable String month, @PathVariable String file,
            HttpServletResponse response) throws Exception
    {
        String key = String.join("/", category, year, month, file);
        checkAccess(category, false, AttachmentPaths.ROOT + storage + "/" + key);
        if (!AttachmentPaths.isKey(key))
        {
            response.setStatus(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        response.setHeader("Cache-Control", "private, no-store");
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setContentType(AttachmentStorage.contentType(key));
        response.setHeader("Content-Disposition", "inline; filename=" + file);
        try
        {
            attachments.read(storage, key, response.getOutputStream());
        }
        catch (Exception e)
        {
            log.warn("读取附件失败，类型 {}，原因 {}", category, e.getClass().getSimpleName());
            if (!response.isCommitted())
            {
                response.resetBuffer();
                response.setStatus(HttpServletResponse.SC_NOT_FOUND);
            }
        }
    }

    private String previewKey(String path)
    {
        return "checkin:preview:" + SecurityUtils.getUserId() + ":" + path;
    }

    private void checkAccess(String category, boolean write, String path)
    {
        String required;
        switch (category)
        {
            case "common":
            case "editor":
                return;
            case "nursing-project":
                required = write ? PROJECT_WRITE_PERMISSIONS : PROJECT_READ_PERMISSIONS;
                break;
            case "room-type":
                required = write ? ROOM_TYPE_WRITE_PERMISSIONS : ROOM_TYPE_READ_PERMISSIONS;
                break;
            case INVOICE_CATEGORY:
            case IDENTITY_CATEGORY:
            case CONTRACT_CATEGORY:
                if (write)
                {
                    if (INVOICE_CATEGORY.equals(category))
                    {
                        throw new AccessDeniedException(INVOICE_READ_ONLY_MESSAGE);
                    }
                    required = CHECK_IN_ADD;
                    break;
                }
                if (permissions.hasPermi(CHECK_IN_QUERY) && permissions.hasPermi(CHECK_IN_SENSITIVE))
                {
                    return;
                }
                if (!INVOICE_CATEGORY.equals(category) && permissions.hasPermi(CHECK_IN_ADD)
                        && Boolean.TRUE.equals(cache.hasKey(previewKey(path))))
                {
                    return;
                }
                throw new AccessDeniedException("请联系管理员授权查看完整入住资料。");
            case "elder-photo":
                required = write ? CHECK_IN_ADD : ELDER_PHOTO_READ_PERMISSIONS;
                break;
            default:
                throw new ServiceException("附件类型无效");
        }
        if (!permissions.hasAnyPermi(required))
        {
            throw new AccessDeniedException("无权操作此类附件");
        }
    }

    /**
     * 通用上传请求（多个）
     */
    @PostMapping("/uploads")
    public AjaxResult uploadFiles(List<MultipartFile> files) throws Exception
    {
        try
        {
            // 上传文件路径
            String filePath = RuoYiConfig.getUploadPath();
            List<String> urls = new ArrayList<String>();
            List<String> fileNames = new ArrayList<String>();
            List<String> newFileNames = new ArrayList<String>();
            List<String> originalFilenames = new ArrayList<String>();
            for (MultipartFile file : files)
            {
                // 三参重载保留文件校验异常的类型，便于区分输入问题和存储故障。
                String fileName = FileUploadUtils.upload(filePath, file, MimeTypeUtils.DEFAULT_ALLOWED_EXTENSION);
                String url = serverConfig.getUrl() + fileName;
                urls.add(url);
                fileNames.add(fileName);
                newFileNames.add(FileUtils.getName(fileName));
                originalFilenames.add(file.getOriginalFilename());
            }
            AjaxResult ajax = AjaxResult.success();
            ajax.put("urls", StringUtils.join(urls, FILE_DELIMETER));
            ajax.put("fileNames", StringUtils.join(fileNames, FILE_DELIMETER));
            ajax.put("newFileNames", StringUtils.join(newFileNames, FILE_DELIMETER));
            ajax.put("originalFilenames", StringUtils.join(originalFilenames, FILE_DELIMETER));
            return ajax;
        }
        catch (Exception e)
        {
            return uploadFailure(e);
        }
    }

    private static AjaxResult uploadFailure(Exception e)
    {
        if (e instanceof InvalidExtensionException)
        {
            return AjaxResult.error("文件格式不支持，请重新选择文件。");
        }
        if (e instanceof FileNameLengthLimitExceededException)
        {
            return AjaxResult.error("文件名过长，请缩短至 " + FileUploadUtils.DEFAULT_FILE_NAME_LENGTH + " 个字符以内。");
        }
        if (e instanceof FileSizeLimitExceededException)
        {
            return AjaxResult.error("文件过大，请压缩后重新上传。");
        }
        if (e instanceof ServiceException)
        {
            // 仅保留 AttachmentStorage.save 明确给出的文件校验提示。
            String message = e.getMessage();
            if (AttachmentStorage.INVALID_UPLOAD.equals(message) || AttachmentStorage.IMAGE_MISMATCH.equals(message))
            {
                return AjaxResult.error(message);
            }
        }
        log.warn("S 文件上传失败，异常类型={}", e.getClass().getSimpleName());
        return AjaxResult.error("文件上传失败，请稍后重试。若问题持续，请联系管理员。");
    }

    /**
     * 本地资源通用下载
     */
    @GetMapping("/download/resource")
    public void resourceDownload(String resource, HttpServletRequest request, HttpServletResponse response)
            throws Exception
    {
        try
        {
            if (!FileUtils.checkAllowDownload(resource))
            {
                throw new Exception(StringUtils.format("资源文件({})非法，不允许下载。 ", resource));
            }
            // 本地资源路径
            String localPath = RuoYiConfig.getProfile();
            // 数据库资源地址
            String downloadPath = localPath + StringUtils.substringAfter(resource, Constants.RESOURCE_PREFIX);
            // 下载名称
            String downloadName = StringUtils.substringAfterLast(downloadPath, "/");
            response.setContentType(MediaType.APPLICATION_OCTET_STREAM_VALUE);
            FileUtils.setAttachmentResponseHeader(response, downloadName);
            FileUtils.writeBytes(downloadPath, response.getOutputStream());
        }
        catch (Exception e)
        {
            log.error("下载文件失败", e);
        }
    }
}
