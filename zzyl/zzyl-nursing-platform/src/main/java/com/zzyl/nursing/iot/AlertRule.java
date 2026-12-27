package com.zzyl.nursing.iot;

import java.math.BigDecimal;
import javax.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

/**
 * 按产品、设备和指标配置的报警阈值、生效时段与持续周期。
 *
 * @author zzyl
 */
@Getter
@Setter
public class AlertRule
{
    static final String ALL_DEVICES = "-1";
    static final int ELDER_ALERT = 0;
    static final int DEVICE_ALERT = 1;

    private Long id;
    @NotBlank(message = "请填写报警规则名称。")
    @Size(max = 80, message = "报警规则名称不能超过 80 个字符。")
    private String alertRuleName;
    @NotBlank(message = "请选择产品。")
    private String productKey;
    private String productName;
    private String moduleId;
    private String moduleName;
    @NotBlank(message = "请选择产品指标。")
    private String functionId;
    private String functionName;
    @NotBlank(message = "请选择全部设备或指定设备。")
    private String iotId = ALL_DEVICES;
    private String deviceName;
    @NotNull(message = "请选择异常类型。")
    @Min(value = 0, message = "请选择老人异常或设备异常。")
    @Max(value = 1, message = "请选择老人异常或设备异常。")
    private Integer alertDataType;
    @NotBlank(message = "请选择比较符。")
    private String operator;
    @NotNull(message = "请填写报警阈值。")
    @Digits(integer = 12, fraction = 6, message = "阈值最多支持 12 位整数和 6 位小数。")
    private BigDecimal value;
    @NotNull(message = "请填写持续周期。")
    @Min(value = 1, message = "持续周期至少为 1 分钟。")
    private Integer duration;
    @NotBlank(message = "请选择报警生效时段。")
    private String alertEffectivePeriod;
    @NotNull(message = "请填写沉默时间。")
    @Min(value = 0, message = "沉默时间不能为负数。")
    private Integer alertSilentPeriod;
    @NotNull(message = "请选择启用状态。")
    @Min(value = 0, message = "请重新选择启用状态。")
    @Max(value = 1, message = "请重新选择启用状态。")
    private Integer status = 1;
    private Integer revision;
    private String createBy;
    private String updateBy;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    /** 演示规则针对全部手表，批次来自数据库创建标记。 */
    public boolean isOfflineSample()
    {
        return Device.SAMPLE_PRODUCT.equals(productKey) && "qx.demo.v1".equals(createBy);
    }
}
