package com.zzyl.nursing.booking;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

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
