package com.zzyl.nursing.booking;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * 家属核对护理账单时可查看的金额、服务记录和确认时间。
 *
 * @author zzyl
 */
@Getter
@Setter
@JsonInclude(JsonInclude.Include.NON_NULL)
public class BillView
{
    private Long id;
    private Long orderId;
    private String projectName;
    private String unit;
    private BigDecimal amount;
    private String elderName;
    private String serviceNote;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime completedAt;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime confirmedAt;
}
