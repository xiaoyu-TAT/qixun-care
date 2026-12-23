package com.zzyl.nursing.service.impl;

import java.util.HashSet;
import java.util.Arrays;
import java.util.List;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.cache.NursingLookupCache;
import com.zzyl.nursing.cache.NursingLookupCache.Region;
import com.zzyl.nursing.domain.NursingOption;
import com.zzyl.nursing.domain.NursingPlan;
import com.zzyl.nursing.domain.NursingProjectPlan;
import com.zzyl.nursing.mapper.NursingPlanMapper;
import com.zzyl.nursing.service.INursingPlanService;

@Service
public class NursingPlanServiceImpl extends ServiceImpl<NursingPlanMapper, NursingPlan> implements INursingPlanService
{
    private final NursingLookupCache cache;

    public NursingPlanServiceImpl(NursingPlanMapper mapper, NursingLookupCache cache)
    {
        this.baseMapper = mapper;
        this.cache = cache;
    }

    @Override
    public NursingPlan selectNursingPlanById(Long id)
    {
        return baseMapper.selectNursingPlanById(id);
    }

    @Override
    public List<NursingPlan> selectNursingPlanList(NursingPlan plan)
    {
        return baseMapper.selectNursingPlanList(plan);
    }

    @Override
    public List<NursingOption> selectProjectOptions()
    {
        return cache.list(Region.PROJECT, NursingOption.class, baseMapper::selectProjectOptions);
    }

    @Override
    @Transactional
    public int insertNursingPlan(NursingPlan plan)
    {
        try
        {
            plan.setId(null);
            int rows = save(plan) ? 1 : 0;
            saveProjects(plan, plan.getCreateBy(), false);
            cache.invalidate(Region.PLAN);
            return rows;
        }
        catch (DuplicateKeyException e)
        {
            throw new ServiceException("护理计划名称已存在");
        }
    }

    @Override
    @Transactional
    public int updateNursingPlan(NursingPlan plan)
    {
        try
        {
            int rows = updateById(plan) ? 1 : 0;
            if (rows == 0)
            {
                throw new ServiceException("护理计划不存在");
            }
            saveProjects(plan, plan.getUpdateBy(), true);
            cache.invalidate(Region.PLAN);
            return rows;
        }
        catch (DuplicateKeyException e)
        {
            throw new ServiceException("护理计划名称已存在");
        }
    }

    private void saveProjects(NursingPlan plan, String operator, boolean editing)
    {
        List<NursingProjectPlan> items = plan.getNursingProjectPlanList();
        // 未提交明细时保留原关联，明确提交空数组时才清空。
        if (items == null)
        {
            return;
        }
        Set<Long> projects = new HashSet<>();
        for (NursingProjectPlan item : items)
        {
            if (!projects.add(item.getProjectId()))
            {
                throw new ServiceException("同一计划不能重复选择护理项目，请调整执行频次");
            }
        }
        if (editing)
        {
            baseMapper.deleteRemovedProjects(plan.getId(), items);
        }
        if (!items.isEmpty())
        {
            try
            {
                baseMapper.saveProjects(plan.getId(), items, operator);
            }
            catch (DataIntegrityViolationException e)
            {
                throw new ServiceException("护理项目不存在或已删除，请重新选择");
            }
        }
    }

    @Override
    @Transactional
    public int deleteNursingPlanByIds(Long[] ids)
    {
        // 关联明细由外键级联删除，等级正在使用的计划禁止删除。
        try
        {
            int rows = baseMapper.deleteBatchIds(Arrays.asList(ids));
            cache.invalidate(Region.PLAN);
            return rows;
        }
        catch (DataIntegrityViolationException e)
        {
            throw new ServiceException("护理等级已绑定所选计划，请先解除关联");
        }
    }

    @Override
    public List<NursingPlan> selectAllPlans()
    {
        return cache.list(Region.PLAN, NursingPlan.class, baseMapper::selectAllPlans);
    }
}
