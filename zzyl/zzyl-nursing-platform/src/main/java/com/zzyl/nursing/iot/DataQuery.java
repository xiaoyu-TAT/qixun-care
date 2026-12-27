package com.zzyl.nursing.iot;

import com.zzyl.common.exception.ServiceException;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

/**
 * 按设备绑定版本、服务属性和上报时段筛选历史读数。
 *
 * @author zzyl
 */
@Getter
@Setter
public class DataQuery
{
    private Long deviceId;
    private Integer bindingVersion;
    private String deviceName;
    private String iotId;
    private String productKey;
    private String serviceId;
    private String functionId;
    @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime startTime;
    @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime endTime;

    public void checkRange()
    {
        if (startTime != null && endTime != null && startTime.isAfter(endTime))
        {
            throw new ServiceException("开始时间不能晚于结束时间，请重新选择。");
        }
    }
}
