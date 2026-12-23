package com.zzyl.nursing.iot;

import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

@Getter
@Setter
public class CommandRecord
{
    private String commandName;
    private boolean success;
    private String createBy;
    private LocalDateTime createTime;
}
