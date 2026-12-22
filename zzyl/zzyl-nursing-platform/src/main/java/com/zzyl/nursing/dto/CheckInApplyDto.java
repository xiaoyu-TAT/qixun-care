package com.zzyl.nursing.dto;

import java.util.List;
import javax.validation.Valid;
import javax.validation.constraints.NotNull;

/** 一次提交的四组入住资料。 */
public class CheckInApplyDto
{
    @NotNull(message = "请填写老人信息")
    @Valid
    private CheckInElderDto checkInElderDto;

    @Valid
    private List<@NotNull(message = "请填写家属信息") ElderFamilyDto> elderFamilyDtoList;

    @NotNull(message = "请填写入住配置")
    @Valid
    private CheckInConfigDto checkInConfigDto;

    @NotNull(message = "请填写签约信息")
    @Valid
    private CheckInContractDto checkInContractDto;

    public CheckInElderDto getCheckInElderDto() { return checkInElderDto; }
    public void setCheckInElderDto(CheckInElderDto checkInElderDto) { this.checkInElderDto = checkInElderDto; }

    public List<ElderFamilyDto> getElderFamilyDtoList() { return elderFamilyDtoList; }
    public void setElderFamilyDtoList(List<ElderFamilyDto> elderFamilyDtoList) { this.elderFamilyDtoList = elderFamilyDtoList; }

    public CheckInConfigDto getCheckInConfigDto() { return checkInConfigDto; }
    public void setCheckInConfigDto(CheckInConfigDto checkInConfigDto) { this.checkInConfigDto = checkInConfigDto; }

    public CheckInContractDto getCheckInContractDto() { return checkInContractDto; }
    public void setCheckInContractDto(CheckInContractDto checkInContractDto) { this.checkInContractDto = checkInContractDto; }
}
