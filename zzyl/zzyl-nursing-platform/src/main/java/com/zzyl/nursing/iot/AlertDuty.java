package com.zzyl.nursing.iot;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.time.LocalDateTime;
import java.util.List;
import lombok.Data;

/**
 * 报警值班详情，包含当前归属、可选接班人和交接记录。
 *
 * @author zzyl
 */
@Data
public class AlertDuty
{
    private Long id;
    private Integer type;
    private Integer status;
    private Long version;
    @JsonIgnore private Long ownerId;
    @JsonIgnore private Long handoverTo;
    private boolean ownerValid;
    private boolean ownedByMe;
    private boolean awaitingMe;
    private String ownerName;
    private String handoverName;
    private List<Candidate> candidates = List.of();
    private List<Event> timeline;

    @Data
    public static class Candidate
    {
        private Long id;
        private String name;
    }

    @Data
    public static class Event
    {
        private String action;
        private LocalDateTime time;
        private String actor;
        private String previousOwner;
        private String target;
        private String reason;
    }
}
