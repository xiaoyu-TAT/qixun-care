package com.zzyl.nursing.service.impl;

import java.util.Arrays;
import java.util.List;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.zzyl.nursing.vo.NursingProjectVo;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.cache.NursingLookupCache;
import com.zzyl.nursing.cache.NursingLookupCache.Region;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import com.zzyl.nursing.mapper.NursingProjectMapper;
import com.zzyl.nursing.domain.NursingProject;
import com.zzyl.nursing.service.INursingProjectService;

/**
 * 护理项目Service业务层处理
 *
 * @author zzyl
 * @date 2026-12-22
 */
@Service
public class NursingProjectServiceImpl extends ServiceImpl<NursingProjectMapper, NursingProject> implements INursingProjectService
{
    private final NursingLookupCache cache;

    public NursingProjectServiceImpl(NursingProjectMapper nursingProjectMapper, NursingLookupCache cache)
    {
        this.baseMapper = nursingProjectMapper;
        this.cache = cache;
    }

    /**
     * 查询护理项目
     *
     * @param id 护理项目主键
     * @return 护理项目
     */
    @Override
    public NursingProject selectNursingProjectById(Long id)
    {
        return getById(id);
    }

    @Override
    public NursingProject selectEnabledProjectById(Long id)
    {
        NursingProject project = getById(id);
        return project != null && Integer.valueOf(1).equals(project.getStatus()) ? project : null;
    }

    /**
     * 查询护理项目列表
     *
     * @param nursingProject 护理项目
     * @return 护理项目
     */
    @Override
    public List<NursingProject> selectNursingProjectList(NursingProject nursingProject)
    {
        return baseMapper.selectNursingProjectList(nursingProject);
    }

    /**
     * 新增护理项目
     *
     * @param nursingProject 护理项目
     * @return 结果
     */
    @Override
    public int insertNursingProject(NursingProject nursingProject)
    {
        try
        {
            nursingProject.setId(null);
            int rows = save(nursingProject) ? 1 : 0;
            cache.invalidate(Region.PROJECT);
            return rows;
        }
        catch (DuplicateKeyException e)
        {
            throw new ServiceException("护理项目名称已存在");
        }
    }

    /**
     * 修改护理项目
     *
     * @param nursingProject 护理项目
     * @return 结果
     */
    @Override
    public int updateNursingProject(NursingProject nursingProject)
    {
        try
        {
            int rows = updateById(nursingProject) ? 1 : 0;
            cache.invalidate(Region.PROJECT);
            return rows;
        }
        catch (DuplicateKeyException e)
        {
            throw new ServiceException("护理项目名称已存在");
        }
    }

    /**
     * 批量删除护理项目
     *
     * @param ids 需要删除的护理项目主键
     * @return 结果
     */
    @Override
    public int deleteNursingProjectByIds(Long[] ids)
    {
        try
        {
            int rows = baseMapper.deleteBatchIds(Arrays.asList(ids));
            cache.invalidate(Region.PROJECT);
            return rows;
        }
        catch (DataIntegrityViolationException e)
        {
            throw new ServiceException("护理计划正在使用所选项目，请先解除关联");
        }
    }

    @Override
    public List<NursingProjectVo> selectAll()
    {
        return cache.list(Region.PROJECT, NursingProjectVo.class, baseMapper::selectAll);
    }
}
