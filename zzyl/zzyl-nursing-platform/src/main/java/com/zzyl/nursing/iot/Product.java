package com.zzyl.nursing.iot;

import lombok.Getter;
import lombok.Setter;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

/**
 * 设备接入时可选的云端产品编号和名称。
 *
 * @author zzyl
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Product
{
    private String productId;
    private String name;
}
