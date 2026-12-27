package com.zzyl.nursing.assistant;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import lombok.Getter;
import lombok.Setter;

/**
 * 栖巡助手的服务端配置，不输出凭据。
 *
 * @author zzyl
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "qixun.dify")
public class DifyProperties
{
    private String baseUrl = "";
    private String apiKey = "";
    private String workflowToken = "";
}
