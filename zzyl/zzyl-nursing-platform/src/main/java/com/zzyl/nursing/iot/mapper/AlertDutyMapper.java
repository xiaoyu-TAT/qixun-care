package com.zzyl.nursing.iot.mapper;

import com.zzyl.nursing.iot.AlertDuty;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Param;

public interface AlertDutyMapper
{
    AlertDuty read(@Param("id") Long id, @Param("user") Long user, @Param("lock") boolean lock);
    List<AlertDuty.Candidate> eligible(@Param("id") Long id, @Param("lock") boolean lock);
    List<AlertDuty.Event> timeline(@Param("id") Long id);

    int change(@Param("duty") AlertDuty duty, @Param("owner") Long owner, @Param("target") Long target);
    void append(@Param("id") Long id, @Param("action") String action, @Param("actor") Long actor,
                @Param("from") Long from, @Param("to") Long to, @Param("reason") String reason);

    void start(@Param("id") Long id, @Param("minutes") int minutes);
    List<Long> due(@Param("now") LocalDateTime now);
    AlertDuty lockDue(@Param("id") Long id, @Param("now") LocalDateTime now);
    int markFollowed(@Param("id") Long id, @Param("now") LocalDateTime now);

    void cancelTransfer(@Param("id") Long id, @Param("previousOwner") Long previousOwner);
    void enqueue(@Param("id") Long id, @Param("user") Long user, @Param("kind") int kind,
                 @Param("version") long version);
}
