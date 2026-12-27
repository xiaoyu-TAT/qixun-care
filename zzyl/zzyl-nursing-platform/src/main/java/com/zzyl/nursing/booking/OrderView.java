package com.zzyl.nursing.booking;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * 护理订单及其履约、评价和账单信息，按查询端返回可用操作。
 *
 * @author zzyl
 */
@Getter
@Setter
@JsonInclude(JsonInclude.Include.NON_NULL)
public class OrderView
{
    private Long id;
    private String projectName;
    private String unit;
    private BigDecimal amount;
    private Integer status;
    private String elderName;
    private String serviceNote;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime startedAt;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime abortedAt;
    private String abortReason;
    private Integer rating;
    private String reviewNote;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime reviewedAt;
    private Boolean canReview;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime serviceTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime completedAt;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime cancelTime;
    private String bedNumber;
    private Boolean canStart;
    private Boolean canComplete;
    private Long startedBy;
    private Long abortedBy;
    private Long completedBy;
    private Long billId;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime confirmedAt;
}
