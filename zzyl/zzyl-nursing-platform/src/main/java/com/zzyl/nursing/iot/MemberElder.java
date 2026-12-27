package com.zzyl.nursing.iot;

import lombok.Getter;
import lombok.Setter;

/**
 * 家属已绑定的在住老人及其床位和手表信息。
 *
 * @author zzyl
 */
@Getter
@Setter
public class MemberElder
{
    private Long mid;
    private Long elderId;
    private String name;
    private String mremark;
    private String bedNumber;
    private String typeName;
    private String iotId;
    private String deviceName;
    private String productKey;
}
