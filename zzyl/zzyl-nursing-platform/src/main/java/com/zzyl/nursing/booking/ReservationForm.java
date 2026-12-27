package com.zzyl.nursing.booking;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.LocalDateTime;
import javax.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;

/**
 * 参观与探访共用的预约信息，探访时通过家属绑定确定长者。
 *
 * @author zzyl
 */
@Getter
@Setter
public class ReservationForm
{
    @NotNull(message = "请选择参观或探访。")
    @Min(value = 0, message = "请选择参观或探访。")
    @Max(value = 1, message = "请选择参观或探访。")
    private Integer type;

    @NotNull(message = "请选择预约时段。")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime time;

    @NotBlank(message = "请填写预约人姓名。")
    @Size(max = 64, message = "预约人姓名不能超过 64 个字符。")
    private String name;

    @NotNull(message = "请填写预约人手机号。")
    @Pattern(regexp = "1[3-9][0-9]{9}", message = "请填写正确的 11 位手机号。")
    private String mobile;

    @Size(max = 64, message = "家人姓名不能超过 64 个字符。")
    private String visitor;
    private Long elderId;
    private Long linkId;
}
