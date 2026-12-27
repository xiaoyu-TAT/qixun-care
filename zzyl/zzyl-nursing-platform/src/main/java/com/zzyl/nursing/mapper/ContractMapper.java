package com.zzyl.nursing.mapper;

import java.time.LocalDateTime;
import org.apache.ibatis.annotations.Param;

public interface ContractMapper
{
    int activateDueContracts(@Param("now") LocalDateTime now);
    int expireContracts(@Param("now") LocalDateTime now);
}
