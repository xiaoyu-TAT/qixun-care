package com.zzyl.nursing.iot;

import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

/**
 * 门禁开门指令的执行结果、操作人和下发时间。
 *
 * @author zzyl
 */
@Getter
@Setter
public class CommandRecord
{
    private String commandName;
    private boolean success;
    private String createBy;
    private LocalDateTime createTime;
}
