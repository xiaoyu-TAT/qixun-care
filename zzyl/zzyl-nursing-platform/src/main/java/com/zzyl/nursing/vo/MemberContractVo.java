package com.zzyl.nursing.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.time.LocalDateTime;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import lombok.Value;

/**
 * 家属可查看的当前合同摘要。编号只保留掩码和尾号，日期沿用合同登记的北京时间。
 *
 * @author zzyl
 */
@Getter
@Setter
public class MemberContractVo
{
    /** 仅用于区分展示内容相同的合同，不能向家属返回内部主键。 */
    @JsonIgnore
    private Long contractId;
    private String contractNo;
    private String elderName;
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDateTime signDate;
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDateTime startTime;
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDateTime endTime;
    private final String status = "生效中";

    @Value
    public static class Page
    {
        List<MemberContractVo> records;
        long total;
        long pages;
        String revision;
    }
}
