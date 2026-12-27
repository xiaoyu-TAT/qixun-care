package com.zzyl.nursing.mapper;

import com.zzyl.nursing.dto.StayChange;
import com.zzyl.nursing.vo.StayTimeline;
import com.zzyl.nursing.vo.StayTimeline.Change;
import com.zzyl.nursing.vo.StayTimeline.Pending;
import java.util.List;
import org.apache.ibatis.annotations.Param;

public interface StayLifecycleMapper
{
    StayTimeline current(@Param("id") Long id, @Param("lock") boolean lock);
    Integer revision(@Param("id") Long id, @Param("lock") boolean lock);
    List<Change> changes(Long id);
    List<Pending> tasks(@Param("id") Long id, @Param("lock") boolean lock);
    List<Pending> orders(@Param("id") Long id, @Param("lock") boolean lock);
    List<Pending> alerts(@Param("stay") StayTimeline stay, @Param("lock") boolean lock);
    int archive(@Param("id") Long id, @Param("bed") Long bed, @Param("change") Change change);
    int renew(@Param("id") Long id, @Param("form") StayChange.Renew form, @Param("change") Change change);
    int extendStay(@Param("id") Long id, @Param("change") Change change);
    int updateFees(@Param("id") Long id, @Param("change") Change change);
    int move(@Param("id") Long id, @Param("bed") Long bed, @Param("change") Change change);
    int close(@Param("id") Long id, @Param("change") Change change);
    int terminate(@Param("id") Long id, @Param("change") Change change);
    int relocate(@Param("stay") StayTimeline stay, @Param("bed") Long bed, @Param("change") Change change);
    int release(@Param("bed") Long bed, @Param("operator") String operator);
}
