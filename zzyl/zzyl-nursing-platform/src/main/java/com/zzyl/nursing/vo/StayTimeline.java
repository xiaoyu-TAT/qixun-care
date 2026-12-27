package com.zzyl.nursing.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;

/**
 * 档案只返回合同摘要和变更，不读取证件、家属电话或协议文件。
 *
 * @author zzyl
 */
@Getter
@Setter
public class StayTimeline
{
    private Long checkInId;
    private String stayState;
    private int version;
    @JsonIgnore private Long elderId;
    @JsonIgnore private Long bedId;
    @JsonIgnore private LocalDateTime openedAt;
    @JsonIgnore private LocalDateTime stayUntil;
    private String bedNumber;
    private BigDecimal bedFee;
    private String contractName;
    private String contractNumber;
    @JsonFormat(pattern = "uuuu-MM-dd HH:mm:ss")
    private LocalDateTime signDate;
    @JsonFormat(pattern = "uuuu-MM-dd HH:mm:ss")
    private LocalDateTime startDate;
    @JsonFormat(pattern = "uuuu-MM-dd HH:mm:ss")
    private LocalDateTime endDate;
    @JsonFormat(pattern = "uuuu-MM-dd HH:mm:ss")
    private LocalDateTime feeEndDate;
    private List<Change> changes;

    @Data
    public static class Change
    {
        private int revision;
        private String actionType;
        private String operatorName;
        @JsonFormat(pattern = "uuuu-MM-dd HH:mm:ss")
        private LocalDateTime changedAt;
        private String oldBedNumber;
        private String newBedNumber;
        private BigDecimal oldBedFee;
        private BigDecimal newBedFee;
        private String oldContractNumber;
        private String oldContractName;
        @JsonFormat(pattern = "uuuu-MM-dd HH:mm:ss")
        private LocalDateTime oldContractFrom;
        @JsonFormat(pattern = "uuuu-MM-dd HH:mm:ss")
        private LocalDateTime oldContractUntil;
        @JsonFormat(pattern = "uuuu-MM-dd HH:mm:ss")
        private LocalDateTime oldSignDate;
        private String newContractNumber;
        @JsonFormat(pattern = "uuuu-MM-dd HH:mm:ss")
        private LocalDateTime newContractUntil;
        private int cancelledTasks;
    }

    @Data
    public static class Pending
    {
        private Long id;
        private String label;
        private Integer status;
        private String taskVersion;
        @JsonFormat(pattern = "uuuu-MM-dd HH:mm:ss")
        private LocalDateTime eventTime;
    }

    @Getter
    @AllArgsConstructor
    public static class Review
    {
        private final int version;
        private final List<Pending> tasks;
        private final List<Pending> orders;
        private final List<Pending> alerts;
    }
}
