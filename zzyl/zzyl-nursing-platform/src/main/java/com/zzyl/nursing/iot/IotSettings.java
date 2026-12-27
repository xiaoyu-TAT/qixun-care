package com.zzyl.nursing.iot;

import lombok.Getter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * IoTDA 应用接入、属性上报队列和门禁指令配置。
 *
 * @author zzyl
 */
@Getter
@Component
public class IotSettings
{
    @Value("${ZZYL_IOT_AK:}")
    private String ak;
    @Value("${ZZYL_IOT_SK:}")
    private String sk;
    @Value("${ZZYL_IOT_REGION:cn-east-3}")
    private String region;
    @Value("${ZZYL_IOT_ENDPOINT:}")
    private String endpoint;
    @Value("${ZZYL_IOT_PROJECT_ID:}")
    private String projectId;
    @Value("${ZZYL_IOT_APP_ID:}")
    private String appId;
    @Value("${ZZYL_IOT_INSTANCE_ID:}")
    private String instanceId;
    @Value("${ZZYL_IOT_AMQP_KEY:}")
    private String amqpKey;
    @Value("${ZZYL_IOT_AMQP_CODE:}")
    private String amqpCode;
    @Value("${ZZYL_IOT_AMQP_QUEUE:DefaultQueue}")
    private String queue;
    @Value("${ZZYL_IOT_AMQP_ENABLED:true}")
    private boolean amqpEnabled;
    @Value("${ZZYL_IOT_DOOR_SERVICE:}")
    private String doorService;
    @Value("${ZZYL_IOT_DOOR_COMMAND:}")
    private String doorCommand;
    @Value("${ZZYL_IOT_DOOR_RESULT:result}")
    private String doorResult;
}
