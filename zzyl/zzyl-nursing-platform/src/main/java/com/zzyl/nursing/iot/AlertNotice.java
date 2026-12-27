package com.zzyl.nursing.iot;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * 报警提醒的投递信息，用于补收、回执和重试。
 *
 * @author zzyl
 */
@Getter
@Setter
@JsonInclude(JsonInclude.Include.NON_NULL)
public class AlertNotice
{
    private Long id;
    private Long alertId;
    private Integer type;
    private Integer notifyType;
    @JsonIgnore private Long userId;
    private Integer attempts;
    private String receiver;
    private LocalDateTime nextRetryAt;
}
