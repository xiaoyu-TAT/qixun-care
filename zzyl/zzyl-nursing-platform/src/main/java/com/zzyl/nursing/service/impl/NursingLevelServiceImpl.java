package com.zzyl.nursing.service.impl;

import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.cache.NursingLookupCache;
import com.zzyl.nursing.cache.NursingLookupCache.Region;
import com.zzyl.nursing.domain.NursingLevel;
import com.zzyl.nursing.domain.NursingOption;
import com.zzyl.nursing.mapper.NursingLevelMapper;
import com.zzyl.nursing.service.INursingLevelService;

@Service
public class NursingLevelServiceImpl implements INursingLevelService
{
    private final NursingLevelMapper mapper;
    private final NursingLookupCache cache;

    public NursingLevelServiceImpl(NursingLevelMapper mapper, NursingLookupCache cache)
    {
        this.mapper = mapper;
        this.cache = cache;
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
    public List<NursingLevel> selectEnabledLevels()
    {
        return cache.list(Region.LEVEL, NursingLevel.class, () -> {
            NursingLevel enabled = new NursingLevel();
            enabled.setStatus(1);
            return mapper.selectNursingLevelList(enabled);
        });
    }

    @Override
    public List<NursingOption> selectPlanOptions()
    {
        return cache.list(Region.PLAN, NursingOption.class, mapper::selectPlanOptions);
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
            int rows = editing ? mapper.updateNursingLevel(level) : mapper.insertNursingLevel(level);
            cache.invalidate(Region.LEVEL);
            return rows;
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
            int rows = mapper.deleteNursingLevelByIds(ids);
            cache.invalidate(Region.LEVEL);
            return rows;
        }
        catch (DataIntegrityViolationException e)
        {
            throw new ServiceException("入住配置已关联该等级，可将等级停用");
        }
    }
}
