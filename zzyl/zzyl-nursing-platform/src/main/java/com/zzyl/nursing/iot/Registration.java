package com.zzyl.nursing.iot;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 新设备密钥仅在注册响应中显示一次，不写入设备表和操作日志。
 *
 * @author zzyl
 */
@Getter
@AllArgsConstructor
public class Registration
{
    private final String iotId;
    private final String secret;
}
