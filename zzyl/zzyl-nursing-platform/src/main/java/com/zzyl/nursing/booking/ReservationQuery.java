package com.zzyl.nursing.booking;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ReservationQuery extends BookingPage
{
    @Min(value = 0, message = "请选择参观或探访。")
    @Max(value = 1, message = "请选择参观或探访。")
    private Integer type;
    @Min(value = 0, message = "请选择预约状态。")
    @Max(value = 3, message = "请选择预约状态。")
    private Integer status;
}
