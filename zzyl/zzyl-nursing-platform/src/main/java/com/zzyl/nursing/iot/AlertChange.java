package com.zzyl.nursing.iot;

import java.util.List;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 报警变更事件，记录触发通知的操作及其收件人。
 *
 * @author zzyl
 */
@Getter
@RequiredArgsConstructor
public class AlertChange
{
    public static final int CREATED = 1;
    public static final int RESOLVED = 2;
    public static final int CLAIMED = 3;
    public static final int ESCALATED = 4;
    public static final int FOLLOW = 5;
    public static final int OFFER = 6;
    public static final int REASSIGN = 7;
    public static final int DUTY_CHANGED = 8;

    private final AlertRecord record;
    private final List<Long> recipients;
    private final int notifyType;
}
