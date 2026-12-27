package com.zzyl.nursing.iot;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 设备读数写入事件，供事务提交后刷新对应绑定的读数快照。
 *
 * @author zzyl
 */
@Getter
@RequiredArgsConstructor
public class ReportStored
{
    private final Device device;
}
