package com.zzyl.nursing.care.mapper;

import com.zzyl.nursing.care.CareRotation.Staff;
import java.util.List;
import java.util.Set;
import lombok.Value;
import org.apache.ibatis.annotations.Param;

public interface CareRotationMapper
{
    @Value
    class Slot
    {
        Long shiftNo;
        Long baseUserId;
        int dayNo;
        Long userId;
    }

    Long lockMenu();
    List<Slot> slots(@Param("lock") boolean lock);
    List<Staff> staff(@Param("ids") Set<Long> ids);
    int clear(@Param("bases") Set<Long> bases);
    int insert(@Param("slots") List<Slot> slots, @Param("operator") Long operator);
}
