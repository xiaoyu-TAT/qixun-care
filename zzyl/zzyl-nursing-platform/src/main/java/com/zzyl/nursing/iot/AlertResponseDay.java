package com.zzyl.nursing.iot;

import lombok.Getter;
import lombok.Setter;

/**
 * 各耗时分别带样本数，跨日合计时按有效样本加权。
 *
 * @author zzyl
 */
@Getter
@Setter
public class AlertResponseDay
{
    private String statDate;
    private long total;
    private long waitingCount;
    private long timedCount;
    private long overdueCount;
    private long responseCount;
    private long responseSeconds;
    private long handlingCount;
    private long handlingSeconds;
    private long completedCount;
    private long completionSeconds;
}
