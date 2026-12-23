package com.zzyl.nursing.iot.mapper;

import com.zzyl.nursing.iot.AlertQuery;
import com.zzyl.nursing.iot.AlertRecord;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Param;

public interface AlertMapper
{
    List<AlertRecord> samples(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);
    LocalDateTime lastPeriod(AlertRecord record);
    void insert(AlertRecord record);
    void addRecipients(AlertRecord record);
    List<Long> recipients(@Param("id") Long id);
    List<AlertRecord> list(@Param("query") AlertQuery query, @Param("user") Long user);
    AlertRecord find(@Param("id") Long id, @Param("user") Long user);
    int resolve(@Param("id") Long id, @Param("user") Long user, @Param("name") String name, @Param("result") String result);
}
