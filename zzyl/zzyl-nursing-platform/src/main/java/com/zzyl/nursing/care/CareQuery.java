package com.zzyl.nursing.care;

import java.time.LocalDate;
import java.time.LocalDateTime;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

/**
 * 护理工作台的筛选条件，按计划执行日生成左闭右开的查询区间。
 *
 * @author zzyl
 */
@Getter
@Setter
public class CareQuery
{
    @Pattern(regexp = "all|pending|incoming|unassigned|reminders|mine", message = "请重新选择任务范围。")
    private String view = "all";

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate day;

    @Min(value = 0, message = "请重新选择班次。")
    @Max(value = 2, message = "请重新选择班次。")
    private Integer shift;

    @Min(value = 0, message = "请重新选择执行状态。")
    @Max(value = 3, message = "请重新选择执行状态。")
    private Integer status;

    @Size(max = 50, message = "长者姓名不能超过 50 个字。")
    private String elderName;

    @Size(max = 50, message = "护理员姓名不能超过 50 个字。")
    private String assigneeName;

    public LocalDateTime getStart()
    {
        return day == null ? null : day.atStartOfDay();
    }

    public LocalDateTime getEnd()
    {
        return day == null ? null : day.plusDays(1).atStartOfDay();
    }
}
