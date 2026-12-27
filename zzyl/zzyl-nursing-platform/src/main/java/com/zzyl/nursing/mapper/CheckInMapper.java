package com.zzyl.nursing.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Param;
import com.zzyl.nursing.domain.CheckIn;
import com.zzyl.nursing.domain.CheckInConfig;
import com.zzyl.nursing.domain.Contract;
import com.zzyl.nursing.domain.Elder;
import com.zzyl.nursing.domain.NursingLevel;
import com.zzyl.nursing.vo.CheckInConfigVo;
import com.zzyl.nursing.vo.CheckInElderVo;
import com.zzyl.nursing.vo.CheckInListVo;

public interface CheckInMapper
{
    List<CheckInListVo> pageQuery(@Param("elderName") String elderName, @Param("idNumber") String idNumber,
            @Param("includeImage") boolean includeImage);
    List<CheckInListVo> search(@Param("elderName") String elderName, @Param("idNumber") String idNumber,
            @Param("includeImage") boolean includeImage, @Param("scope") String scope);
    int occupy(@Param("bedId") Long bedId, @Param("operator") String operator);
    NursingLevel lockEnabledLevel(Long id);
    Elder lockElder(String idCardNo);
    int insertElder(Elder elder);
    int updateElder(Elder elder);
    int insertCheckIn(CheckIn checkIn);
    int insertConfig(CheckInConfig config);
    int insertContract(Contract contract);

    CheckIn checkIn(Long id);
    Long activeByBed(Long bedId);
    CheckInElderVo elder(Long id);
    CheckInConfigVo config(Long checkInId);
    Contract contract(Long checkInId);
}
