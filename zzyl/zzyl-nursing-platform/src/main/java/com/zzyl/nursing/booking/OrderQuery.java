package com.zzyl.nursing.booking;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;

/**
 * 管理端和家属端共用的护理订单状态筛选及分页条件。
 *
 * @author zzyl
 */
@Getter
@Setter
public class OrderQuery extends BookingPage
{
    @Min(value = 0, message = "请选择有效的订单状态。")
    @Max(value = 4, message = "请选择有效的订单状态。")
    private Integer status;
}
