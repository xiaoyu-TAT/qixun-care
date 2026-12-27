package com.zzyl.nursing.iot;

import lombok.Getter;
import lombok.Setter;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

/**
 * 手表指标在某一小时或某一天的平均值，缺少读数时保留空值。
 *
 * @author zzyl
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class HealthPoint
{
    private int slot;
    private Double dataValue;
}
