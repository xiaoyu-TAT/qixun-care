package com.zzyl.nursing.service.impl;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.BeanUtils;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.common.utils.SecurityUtils;
import com.zzyl.nursing.domain.Bed;
import com.zzyl.nursing.domain.CheckIn;
import com.zzyl.nursing.domain.CheckInConfig;
import com.zzyl.nursing.domain.Contract;
import com.zzyl.nursing.domain.Elder;
import com.zzyl.nursing.domain.NursingLevel;
import com.zzyl.nursing.domain.Room;
import com.zzyl.nursing.dto.CheckInApplyDto;
import com.zzyl.nursing.dto.CheckInConfigDto;
import com.zzyl.nursing.dto.CheckInContractDto;
import com.zzyl.nursing.dto.CheckInElderDto;
import com.zzyl.nursing.dto.ElderFamilyDto;
import com.zzyl.nursing.mapper.CheckInMapper;
import com.zzyl.nursing.mapper.FacilityMapper;
import com.zzyl.nursing.service.ContractNumberGenerator;
import com.zzyl.nursing.service.ICheckInService;
import com.zzyl.nursing.vo.CheckInDetailVo;
import com.zzyl.nursing.vo.CheckInElderVo;
import com.zzyl.nursing.vo.CheckInListVo;
import com.zzyl.nursing.vo.ElderFamilyVo;

/**
 * 办理入住时锁定床位、房间和护理等级，在同一事务内登记老人、费用及合同。
 *
 * @author zzyl
 */
@Service
public class CheckInServiceImpl implements ICheckInService
{
    private static final int ELDER_IN_RESIDENCE = 1;
    private static final int ELDER_CHECKING_OUT = 4;

    private final CheckInMapper mapper;
    private final FacilityMapper facilities;
    private final ContractNumberGenerator numbers;
    private final ObjectMapper json;

    public CheckInServiceImpl(CheckInMapper mapper, FacilityMapper facilities,
            ContractNumberGenerator numbers, ObjectMapper json)
    {
        this.mapper = mapper;
        this.facilities = facilities;
        this.numbers = numbers;
        this.json = json;
    }

    @Override
    public List<CheckInListVo> pageQuery(String elderName, String idNumber)
    {
        // 头像和入住详情使用同一项查看权限，列表权限只允许查看脱敏信息。
        return mapper.pageQuery(elderName, idNumber, SecurityUtils.hasPermi("nursing:checkIn:query"));
    }

    @Override
    public List<CheckInListVo> search(String elderName, String idNumber, String scope)
    {
        return mapper.search(elderName, idNumber, SecurityUtils.hasPermi("nursing:checkIn:query"), scope);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int apply(CheckInApplyDto form, String operator)
    {
        CheckInConfigDto config = form.getCheckInConfigDto();
        checkDates(config);
        try
        {
            if (mapper.occupy(config.getBedId(), operator) != 1)
            {
                throw new ServiceException("床位不存在或已被占用，请重新选择");
            }
            Bed bed = facilities.bed(config.getBedId());
            Room room = facilities.lockRoom(bed.getRoomId());
            NursingLevel level = mapper.lockEnabledLevel(config.getNursingLevelId());
            checkSelection(config, room, level);

            Elder elder = saveElder(form.getCheckInElderDto(), bed, operator);
            CheckIn stay = saveCheckIn(elder, level, form, operator);
            saveConfig(config, stay.getId(), level, room, operator);
            saveContract(form.getCheckInContractDto(), stay, operator);
            return 1;
        }
        catch (DuplicateKeyException | ConcurrencyFailureException e)
        {
            throw new ServiceException("老人、床位或合同信息已变更，请刷新后确认入住状态");
        }
        catch (DataAccessException e)
        {
            throw new ServiceException("入住数据无法保存，请检查选择的等级、房间和床位");
        }
    }

    private void checkDates(CheckInConfigDto config)
    {
        if (config.getEndDate().isBefore(config.getStartDate()))
        {
            throw new ServiceException("入住结束时间不能早于开始时间");
        }
        if (config.getFeeEndDate().isBefore(config.getFeeStartDate()))
        {
            throw new ServiceException("费用结束时间不能早于开始时间");
        }
    }

    private void checkSelection(CheckInConfigDto config, Room room, NursingLevel level)
    {
        if (room == null || room.getTypeStatus() != 1 || !matchesLocation(config, room))
        {
            throw new ServiceException("房型已停用或床位归属不一致，请重新选择");
        }
        if (level == null)
        {
            throw new ServiceException("护理等级不存在或已停用");
        }
        if (feeChanged(config.getNursingFee(), level.getFee()) || feeChanged(config.getBedFee(), room.getPrice()))
        {
            throw new ServiceException("护理费或床位费已变化，请重新选择护理等级和床位");
        }
    }

    private boolean matchesLocation(CheckInConfigDto config, Room room)
    {
        if (config.getRoomId() != null && !room.getId().equals(config.getRoomId()))
        {
            return false;
        }
        return config.getFloorId() == null || room.getFloorId().equals(config.getFloorId());
    }

    private boolean feeChanged(BigDecimal submitted, BigDecimal current)
    {
        return submitted != null && current.compareTo(submitted) != 0;
    }

    private Elder saveElder(CheckInElderDto input, Bed bed, String operator)
    {
        Elder elder = new Elder();
        BeanUtils.copyProperties(input, elder);
        elder.setIdCardNo(input.getIdCardNo().toUpperCase(Locale.ROOT));
        elder.setBedId(bed.getId());
        elder.setBedNumber(bed.getBedNumber());
        Elder current = mapper.lockElder(elder.getIdCardNo());
        if (current == null)
        {
            elder.setCreateBy(operator);
            requireOne(mapper.insertElder(elder));
        }
        else
        {
            if (current.getStatus() == ELDER_IN_RESIDENCE || current.getStatus() == ELDER_CHECKING_OUT)
            {
                throw new ServiceException("该老人已在住或正在办理退住");
            }
            elder.setId(current.getId());
            elder.setUpdateBy(operator);
            requireOne(mapper.updateElder(elder));
        }
        return elder;
    }

    private CheckIn saveCheckIn(Elder elder, NursingLevel level, CheckInApplyDto form, String operator)
    {
        CheckIn stay = new CheckIn();
        stay.setElderId(elder.getId());
        stay.setElderName(elder.getName());
        stay.setIdCardNo(elder.getIdCardNo());
        stay.setStartDate(form.getCheckInConfigDto().getStartDate());
        stay.setEndDate(form.getCheckInConfigDto().getEndDate());
        stay.setBedId(elder.getBedId());
        stay.setBedNumber(elder.getBedNumber());
        stay.setNursingLevelName(level.getName());
        stay.setRemark(serializeFamily(form.getElderFamilyDtoList()));
        stay.setCreateBy(operator);
        requireOne(mapper.insertCheckIn(stay));
        return stay;
    }

    private void saveConfig(CheckInConfigDto input, Long id, NursingLevel level, Room room, String operator)
    {
        CheckInConfig config = new CheckInConfig();
        BeanUtils.copyProperties(input, config);
        config.setCheckInId(id);
        config.setNursingLevelName(level.getName());
        config.setNursingFee(level.getFee());
        config.setBedFee(room.getPrice());
        config.setDeposit(orZero(input.getDeposit()));
        config.setInsurancePayment(orZero(input.getInsurancePayment()));
        config.setGovernmentSubsidy(orZero(input.getGovernmentSubsidy()));
        config.setOtherFees(orZero(input.getOtherFees()));
        config.setCreateBy(operator);
        requireOne(mapper.insertConfig(config));
    }

    private void saveContract(CheckInContractDto input, CheckIn stay, String operator)
    {
        LocalDateTime now = LocalDateTime.now(ZoneId.of("Asia/Shanghai")).withNano(0);
        Contract contract = new Contract();
        BeanUtils.copyProperties(input, contract);
        contract.setCheckInId(stay.getId());
        contract.setContractNumber(numbers.next(now));
        contract.setElderId(stay.getElderId());
        contract.setElderName(stay.getElderName());
        contract.setStartDate(stay.getStartDate());
        contract.setEndDate(stay.getEndDate());
        contract.setStatus(stay.getStartDate().isAfter(now) ? 0 : stay.getEndDate().isBefore(now) ? 2 : 1);
        contract.setCreateBy(operator);
        requireOne(mapper.insertContract(contract));
    }

    private static BigDecimal orZero(BigDecimal amount)
    {
        return amount == null ? BigDecimal.ZERO : amount;
    }

    private static void requireOne(int count)
    {
        if (count != 1)
        {
            throw new ServiceException("入住资料已变更，未完成办理");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public CheckInDetailVo activeByBed(Long bedId)
    {
        Long id = mapper.activeByBed(bedId);
        if (id == null)
        {
            throw new ServiceException("该床位当前没有有效入住，请到入住办理核对预留或到期记录。");
        }
        return detail(id);
    }

    @Override
    @Transactional(readOnly = true)
    public CheckInDetailVo detail(Long id)
    {
        CheckIn stay = mapper.checkIn(id);
        if (stay == null)
        {
            throw new ServiceException("入住记录不存在");
        }
        CheckInElderVo elder;
        if (Integer.valueOf(1).equals(stay.getStatus()))
        {
            // 再次入住会更新老人主档。历史详情只呈现该次留存的基本信息。
            elder = new CheckInElderVo();
            elder.setId(stay.getElderId());
            elder.setName(stay.getElderName());
            elder.setIdCardNo(stay.getIdCardNo());
        }
        else
        {
            elder = mapper.elder(stay.getElderId());
            elder.setAge(Period.between(elder.getBirthday(), LocalDate.now()).getYears());
        }
        CheckInDetailVo detail = new CheckInDetailVo();
        detail.setCheckInElderVo(elder);
        detail.setElderFamilyVoList(readFamily(stay.getRemark()));
        detail.setCheckInConfigVo(mapper.config(id));
        detail.setContract(mapper.contract(id));
        return detail;
    }

    private String serializeFamily(List<ElderFamilyDto> family)
    {
        try
        {
            return family == null ? "[]" : json.writeValueAsString(family);
        }
        catch (JsonProcessingException e)
        {
            throw new ServiceException("家属信息无法保存");
        }
    }

    private List<ElderFamilyVo> readFamily(String remark)
    {
        try
        {
            return remark == null ? List.of() : json.readValue(remark, new TypeReference<List<ElderFamilyVo>>() {});
        }
        catch (JsonProcessingException e)
        {
            throw new ServiceException("家属信息无法读取");
        }
    }
}
