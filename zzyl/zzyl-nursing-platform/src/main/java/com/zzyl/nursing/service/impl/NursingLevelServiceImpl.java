package com.zzyl.nursing.service.impl;

import java.util.Arrays;
import java.util.List;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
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

/**
 * 维护护理等级与计划的绑定关系，变更后同步失效等级和计划缓存。
 *
 * @author zzyl
 */
@Service
public class NursingLevelServiceImpl extends ServiceImpl<NursingLevelMapper, NursingLevel> implements INursingLevelService
{
    private final NursingLookupCache cache;

    public NursingLevelServiceImpl(NursingLevelMapper mapper, NursingLookupCache cache)
    {
        this.baseMapper = mapper;
        this.cache = cache;
    }

    @Override
    public NursingLevel selectNursingLevelById(Long id)
    {
        return baseMapper.selectNursingLevelById(id);
    }

    @Override
    public List<NursingLevel> selectNursingLevelList(NursingLevel level)
    {
        return baseMapper.selectNursingLevelList(level);
    }

    @Override
    public List<NursingLevel> selectEnabledLevels()
    {
        return cache.list(Region.LEVEL, NursingLevel.class, () -> {
            NursingLevel enabled = new NursingLevel();
            enabled.setStatus(1);
            return baseMapper.selectNursingLevelList(enabled);
        });
    }

    @Override
    public List<NursingOption> selectPlanOptions()
    {
        return cache.list(Region.PLAN, NursingOption.class, baseMapper::selectPlanOptions);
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
            if (!editing)
            {
                level.setId(null);
            }
            int rows = (editing ? updateById(level) : save(level)) ? 1 : 0;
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
            int rows = baseMapper.deleteBatchIds(Arrays.asList(ids));
            cache.invalidate(Region.LEVEL);
            return rows;
        }
        catch (DataIntegrityViolationException e)
        {
            throw new ServiceException("入住配置已关联该等级，可将等级停用");
        }
    }
}
