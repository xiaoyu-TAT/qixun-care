package com.zzyl.nursing.iot;

import lombok.Getter;
import lombok.Setter;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class HealthPoint
{
    private int slot;
    private Double dataValue;
}
