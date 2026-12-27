package com.zzyl.nursing.booking;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * 家属确认的护理项目和计价快照，用于核对报价与重复提交的订单。
 *
 * @author zzyl
 */
@Getter
@Setter
public class CareOrder
{
    @JsonIgnore
    private Long id;
    @JsonIgnore
    private Long linkId;
    @JsonIgnore
    private Long elderId;
    @JsonIgnore
    private Long checkInId;
    @JsonIgnore
    private Long projectId;
    private String projectName;
    private String unit;
    private BigDecimal amount;
    private String elderName;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime serviceTime;

    boolean matches(OrderForm.Submit form)
    {
        return linkId.equals(form.getLinkId()) && elderId.equals(form.getElderId())
            && projectId.equals(form.getProjectId()) && serviceTime.equals(form.getServiceTime())
            && projectName.equals(form.getExpectedName()) && unit.equals(form.getExpectedUnit())
            && amount.compareTo(form.getExpectedAmount()) == 0;
    }
}
