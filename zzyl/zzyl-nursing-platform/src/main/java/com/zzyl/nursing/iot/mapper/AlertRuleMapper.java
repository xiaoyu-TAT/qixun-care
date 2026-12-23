package com.zzyl.nursing.iot.mapper;

import com.zzyl.nursing.iot.AlertRule;
import com.zzyl.nursing.iot.CareAssignment;
import com.zzyl.nursing.iot.Receiver;
import java.util.List;
import org.apache.ibatis.annotations.Param;

public interface AlertRuleMapper
{
    List<AlertRule> list(@Param("name") String name, @Param("product") String product,
                         @Param("function") String function, @Param("status") Integer status);
    AlertRule find(@Param("id") Long id);
    AlertRule lock(@Param("id") Long id);
    void insert(AlertRule rule);
    int update(AlertRule rule);
    int status(@Param("id") Long id, @Param("status") int status, @Param("user") String user);
    int delete(@Param("id") Long id);
    List<Receiver> staff(@Param("role") String role);
    List<CareAssignment> assignments();
    Long lockResident(@Param("id") Long id);
    void clearNurses(@Param("id") Long id);
    void addNurses(@Param("id") Long id, @Param("nurses") List<Long> nurses);
}
