package com.zzyl.nursing.service.impl;

import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.domain.NursingLevel;
import com.zzyl.nursing.domain.NursingOption;
import com.zzyl.nursing.mapper.NursingLevelMapper;
import com.zzyl.nursing.service.INursingLevelService;

@Service
public class NursingLevelServiceImpl implements INursingLevelService
{
    private final NursingLevelMapper mapper;

    public NursingLevelServiceImpl(NursingLevelMapper mapper)
    {
        this.mapper = mapper;
    }

    @Override
    public NursingLevel selectNursingLevelById(Long id)
    {
        return mapper.selectNursingLevelById(id);
    }

    @Override
    public List<NursingLevel> selectNursingLevelList(NursingLevel level)
    {
        return mapper.selectNursingLevelList(level);
    }

    @Override
    public List<NursingOption> selectPlanOptions()
    {
        return mapper.selectPlanOptions();
    }

    @Override
    public int insertNursingLevel(NursingLevel level)
    {
        return save(level, false);
    }

    @Override
    public int updateNursingLevel(NursingLevel level)
    {
        return save(level, true);
    }

    private int save(NursingLevel level, boolean editing)
    {
        try
        {
            return editing ? mapper.updateNursingLevel(level) : mapper.insertNursingLevel(level);
        }
        catch (DuplicateKeyException e)
        {
            throw new ServiceException("等级名称已存在，或该计划已绑定其他护理等级");
        }
        catch (DataIntegrityViolationException e)
        {
            throw new ServiceException("护理计划不存在或已删除，请重新选择");
        }
    }

    @Override
    public int deleteNursingLevelByIds(Long[] ids)
    {
        try
        {
            return mapper.deleteNursingLevelByIds(ids);
        }
        catch (DataIntegrityViolationException e)
        {
            throw new ServiceException("入住配置已关联该等级，可将等级停用");
        }
    }
}
