package com.zzyl.oss;

import java.io.InputStream;
import java.io.OutputStream;
import javax.annotation.PreDestroy;
import com.aliyun.sdk.service.oss2.OSSClient;
import com.aliyun.sdk.service.oss2.credentials.EnvironmentVariableCredentialsProvider;
import com.aliyun.sdk.service.oss2.models.DeleteObjectRequest;
import com.aliyun.sdk.service.oss2.models.GetObjectRequest;
import com.aliyun.sdk.service.oss2.models.GetObjectResult;
import com.aliyun.sdk.service.oss2.models.PutObjectRequest;
import com.aliyun.sdk.service.oss2.transport.BinaryData;
import com.zzyl.common.utils.file.AttachmentPaths;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;

/**
 * 按部署环境隔离阿里云 OSS 私有附件，读取和回收时校验业务路径。
 *
 * @author zzyl
 */
@Component("aliyunOSSOperator")
@ConditionalOnProperty(prefix = "aliyun.oss", name = "enabled", havingValue = "true")
public class AliyunOssClient
{
    private final OSSClient client;
    private final String bucket;
    private final String prefix;

    public AliyunOssClient(AliyunOssSettings config)
    {
        Assert.hasText(config.getBucketName(), "请设置 ZZYL_OSS_BUCKET");
        Assert.hasText(config.getRegion(), "请设置 ZZYL_OSS_REGION");
        Assert.isTrue(config.getEndpoint() != null && config.getEndpoint().startsWith("https://"),
                "ZZYL_OSS_ENDPOINT 需要使用 HTTPS");
        Assert.isTrue(config.getEnvironment().matches("[a-z][a-z0-9-]{0,23}"), "OSS 环境名称不合法");
        bucket = config.getBucketName();
        prefix = "zzyl/" + config.getEnvironment() + "/";
        // 若依使用的 Spring Boot 管理了旧版 HttpClient 5，使用 SDK 内置的 4.x 传输实现。
        client = OSSClient.newBuilder().useApacheHttpClient4(true)
                .endpoint(config.getEndpoint()).region(config.getRegion())
                .credentialsProvider(new EnvironmentVariableCredentialsProvider()).build();
    }

    private String objectName(String key)
    {
        Assert.isTrue(AttachmentPaths.isKey(key), "附件路径无效");
        return prefix + key;
    }

    public void upload(String key, InputStream input, long size, String contentType)
    {
        client.putObject(PutObjectRequest.newBuilder().bucket(bucket).key(objectName(key))
                .forbidOverwrite(true).objectAcl("private").contentType(contentType)
                .body(BinaryData.fromStream(input, size)).build());
    }

    public void download(String key, OutputStream output) throws Exception
    {
        try (GetObjectResult result = client.getObject(GetObjectRequest.newBuilder()
                .bucket(bucket).key(objectName(key)).build()))
        {
            result.body().transferTo(output);
        }
    }

    /** 只用于回收明确归本次上传所创建的对象，不接受前端传入任意对象名。 */
    public void delete(String key)
    {
        client.deleteObject(DeleteObjectRequest.newBuilder().bucket(bucket).key(objectName(key)).build());
    }

    @PreDestroy
    public void close() throws Exception
    {
        client.close();
    }
}
