package com.zzyl.nursing.service;

import java.util.List;
import com.zzyl.nursing.dto.CheckInApplyDto;
import com.zzyl.nursing.vo.CheckInDetailVo;
import com.zzyl.nursing.vo.CheckInListVo;

public interface ICheckInService
{
    List<CheckInListVo> pageQuery(String elderName, String idNumber);

    List<CheckInListVo> search(String elderName, String idNumber, String scope);

    int apply(CheckInApplyDto form, String operator);

    CheckInDetailVo detail(Long id);

    CheckInDetailVo activeByBed(Long bedId);
}
