package com.zzyl.nursing.iot;

import lombok.Getter;
import lombok.Setter;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Binding
{
    private Long id;
    private String label;
    private String path;
    private Integer physicalLocationType;
}
