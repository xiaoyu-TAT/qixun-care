package com.zzyl.nursing.booking;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.LocalDateTime;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/**
 * 参观或探访时段的开放状态、名额与调整版本。
 *
 * @author zzyl
 */
@Getter
@Setter
public class VisitSlot
{
    @JsonIgnore
    private Long id;

    @NotNull(message = "请选择参观或探访。")
    @Min(value = 0, message = "请选择参观或探访。")
    @Max(value = 1, message = "请选择参观或探访。")
    private Integer type;

    @NotNull(message = "请选择预约时段。")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime time;

    @NotNull(message = "请填写预约名额。")
    @Min(value = 1, message = "至少需要一个名额，暂停预约请选择停约。")
    @Max(value = 999, message = "每个时段最多开放 999 个名额。")
    private Integer capacity;

    @NotNull(message = "请选择时段是否开放。")
    @Min(value = 0, message = "请选择时段是否开放。")
    @Max(value = 1, message = "请选择时段是否开放。")
    private Integer enabled;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Integer booked;
    private Integer revision;
}
