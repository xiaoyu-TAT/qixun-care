package com.zzyl.nursing.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * 家属可查看的当前合同摘要。编号只保留掩码和尾号，日期沿用合同登记的北京时间。
 *
 * @author zzyl
 */
@Getter
@Setter
public class MemberContractVo
{
    private String contractNo;
    private String elderName;
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDateTime signDate;
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDateTime startTime;
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDateTime endTime;
    private final String status = "生效中";
}
