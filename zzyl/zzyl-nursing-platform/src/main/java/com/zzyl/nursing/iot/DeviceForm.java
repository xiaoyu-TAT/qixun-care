package com.zzyl.nursing.iot;

import javax.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;

/**
 * 注册、导入或编辑设备时提交的设备信息和绑定目标。
 *
 * @author zzyl
 */
@Getter
@Setter
public class DeviceForm
{
    private Long id;

    @Pattern(regexp = "[a-zA-Z0-9_-]{1,128}", message = "请填写正确的云端设备 ID")
    private String iotId;

    @NotBlank(message = "请填写设备标识码")
    @Pattern(regexp = "[a-zA-Z0-9_-]{1,64}", message = "请使用 1 至 64 位字母、数字、下划线或短横线作为标识码")
    private String nodeId;

    @NotBlank(message = "请填写设备名称")
    @Size(max = 64, message = "设备名称请控制在 64 个字符以内")
    private String deviceName;

    @NotBlank(message = "请选择所属产品")
    @Size(max = 64, message = "请重新选择所属产品")
    private String productKey;

    @NotNull(message = "请选择设备类型")
    @Min(value = 0, message = "请选择随身设备或固定设备")
    @Max(value = 1, message = "请选择随身设备或固定设备")
    private Integer locationType;

    private Integer physicalLocationType;

    @NotNull(message = "请选择在住老人或接入位置")
    @Positive(message = "请重新选择在住老人或接入位置")
    private Long bindingLocation;
}
