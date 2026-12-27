package com.zzyl.oss;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 绑定阿里云 OSS 访问端点、存储桶、地域和环境目录。
 *
 * @author zzyl
 */
@Component("aliyunOSSProperties")
@ConfigurationProperties(prefix = "aliyun.oss")
public class AliyunOssSettings
{
    private String endpoint;
    private String bucketName;
    private String region;
    private String environment = "dev";

    public String getEndpoint() { return endpoint; }
    public void setEndpoint(String endpoint) { this.endpoint = endpoint; }
    public String getBucketName() { return bucketName; }
    public void setBucketName(String bucketName) { this.bucketName = bucketName; }
    public String getRegion() { return region; }
    public void setRegion(String region) { this.region = region; }
    public String getEnvironment() { return environment; }
    public void setEnvironment(String environment) { this.environment = environment; }
}
