package com.zzyl.nursing.booking;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * 到访预约的展示信息，包含脱敏手机号及可取消、可确认状态。
 *
 * @author zzyl
 */
@Getter
@Setter
public class ReservationView
{
    private Long id;
    private Integer type;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime time;
    private String name;
    private String visitor;
    private String mobile;
    private Integer status;
    private boolean cancellable;
    private boolean confirmable;
}
