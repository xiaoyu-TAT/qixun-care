package com.zzyl.nursing.iot.mapper;

import com.zzyl.nursing.iot.AlertQuery;
import com.zzyl.nursing.iot.AlertRecord;
import java.time.LocalDateTime;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import org.apache.ibatis.annotations.Param;

public interface AlertMapper
{
    @Getter
    @Setter
    class Scope
    {
        private LocalDateTime since;
        private LocalDateTime until;
        private Long elderId;
    }

    List<AlertRecord> reportTimeouts(@Param("deviceId") Long deviceId, @Param("now") LocalDateTime now,
                                     @Param("minutes") int minutes);
    List<AlertRecord> sources(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);
    Scope lockSource(@Param("source") AlertRecord source, @Param("type") int type);
    List<AlertRecord> minutes(@Param("source") AlertRecord source, @Param("start") LocalDateTime start,
                              @Param("end") LocalDateTime end);
    boolean overlaps(@Param("source") AlertRecord source, @Param("start") LocalDateTime start,
                     @Param("end") LocalDateTime end, @Param("since") LocalDateTime since);
    void insert(AlertRecord record);
    void addRecipients(AlertRecord record);
    List<Long> recipients(@Param("id") Long id);
    List<AlertRecord> list(@Param("query") AlertQuery query, @Param("user") Long user);
    AlertRecord find(@Param("id") Long id, @Param("user") Long user);
    boolean canHandle(@Param("user") Long user);
    int claim(@Param("id") Long id, @Param("user") Long user);
    int resolve(@Param("id") Long id, @Param("user") Long user, @Param("name") String name, @Param("result") String result);
}
