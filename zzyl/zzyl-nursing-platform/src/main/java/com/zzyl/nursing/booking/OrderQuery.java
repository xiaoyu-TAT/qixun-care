package com.zzyl.nursing.booking;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class OrderQuery extends BookingPage
{
    @Min(value = 0, message = "请选择有效的订单状态。")
    @Max(value = 2, message = "请选择有效的订单状态。")
    private Integer status;
}
