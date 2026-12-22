package com.zzyl.nursing.vo;

import com.zzyl.nursing.domain.Contract;
import java.util.List;

/** 按入住 ID 组装的只读详情。 */
public class CheckInDetailVo
{
    private CheckInElderVo checkInElderVo;
    private List<ElderFamilyVo> elderFamilyVoList;
    private CheckInConfigVo checkInConfigVo;
    private Contract contract;

    public CheckInElderVo getCheckInElderVo() { return checkInElderVo; }
    public void setCheckInElderVo(CheckInElderVo checkInElderVo) { this.checkInElderVo = checkInElderVo; }

    public List<ElderFamilyVo> getElderFamilyVoList() { return elderFamilyVoList; }
    public void setElderFamilyVoList(List<ElderFamilyVo> elderFamilyVoList) { this.elderFamilyVoList = elderFamilyVoList; }

    public CheckInConfigVo getCheckInConfigVo() { return checkInConfigVo; }
    public void setCheckInConfigVo(CheckInConfigVo checkInConfigVo) { this.checkInConfigVo = checkInConfigVo; }

    public Contract getContract() { return contract; }
    public void setContract(Contract contract) { this.contract = contract; }
}
