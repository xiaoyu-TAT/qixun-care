package com.zzyl.nursing.iot;

import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

/**
 * 设备档案，记录云端标识、当前绑定对象和绑定版本。
 *
 * @author zzyl
 */
@Getter
@Setter
public class Device
{
    static final String SAMPLE_PRODUCT = "qx-demo-band";
    private Long id;
    private String iotId;
    private String nodeId;
    private String deviceName;
    private String productKey;
    private String productName;
    private Integer locationType;
    private Integer physicalLocationType;
    private Long bindingLocation;
    private String deviceDescription;
    private String remark;
    private boolean managed;
    private LocalDateTime bindingTime;
    private Integer bindingVersion;
    @com.fasterxml.jackson.annotation.JsonIgnore
    private boolean rebound;
    private String createBy;
    private String updateBy;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private String deviceStatus;
    private String activeTime;

    /**
     * 与 AlertMapper 中的正式设备筛选保持一致，只识别本批次的离线手表。
     *
     * @return 当前设备是否为只读的离线手表样例
     */
    public boolean isOfflineSample()
    {
        return isOfflineBand(productKey, iotId, managed);
    }

    static boolean isOfflineBand(String productKey, String iotId, boolean managed)
    {
        return !managed && SAMPLE_PRODUCT.equals(productKey) && iotId != null && iotId.matches("qx[.]demo[.]v1[.]band[0-9]+");
    }

    public int getHaveEntranceGuard()
    {
        return !isOfflineSample() && productName != null && productName.contains("门禁") ? 1 : 0;
    }
}
