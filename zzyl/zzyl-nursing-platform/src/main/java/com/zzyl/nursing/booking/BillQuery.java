package com.zzyl.nursing.booking;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.Pattern;
import lombok.Getter;
import lombok.Setter;

/**
 * 家属按成账月份、长者和核对状态筛选护理账单的条件。
 *
 * @author zzyl
 */
@Getter
@Setter
public class BillQuery extends BookingPage
{
    @Pattern(regexp = "[1-9][0-9]{3}-(0[1-9]|1[0-2])", message = "请选择正确的账单月份。")
    private String month;
    private Long elderId;
    @Min(value = 0, message = "请选择待核对或已核对。")
    @Max(value = 1, message = "请选择待核对或已核对。")
    private Integer confirmed;
}
