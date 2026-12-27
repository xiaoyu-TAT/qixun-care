package com.zzyl.nursing.vo;

import com.zzyl.nursing.domain.Contract;
import java.util.List;
import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;

/**
 * 按入住 ID 组装的只读详情。
 *
 * @author zzyl
 */
@ApiModel("入住详情")
public class CheckInDetailVo
{
    @ApiModelProperty("老人基本信息")
    private CheckInElderVo checkInElderVo;
    @ApiModelProperty("本次入住登记的家属列表")
    private List<ElderFamilyVo> elderFamilyVoList;
    @ApiModelProperty("入住期限、床位及费用详情")
    private CheckInConfigVo checkInConfigVo;
    @ApiModelProperty("入住合同")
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
