package com.zzyl.nursing.service;

import java.util.List;
import com.baomidou.mybatisplus.extension.service.IService;
import com.zzyl.nursing.vo.NursingProjectVo;
import com.zzyl.nursing.domain.NursingProject;

/**
 * 护理项目Service接口
 *
 * @author zzyl
 * @date 2026-12-22
 */
public interface INursingProjectService extends IService<NursingProject>
{
    /**
     * 查询护理项目
     *
     * @param id 护理项目主键
     * @return 护理项目
     */
    public NursingProject selectNursingProjectById(Long id);

    /**
     * 家属端仅可查看当前启用的项目。
     *
     * @param id 护理项目主键
     * @return 启用的护理项目，项目不存在或已停用时返回 null
     */
    NursingProject selectEnabledProjectById(Long id);

    /**
     * 查询护理项目列表
     *
     * @param nursingProject 护理项目
     * @return 护理项目集合
     */
    public List<NursingProject> selectNursingProjectList(NursingProject nursingProject);

    /**
     * 新增护理项目
     *
     * @param nursingProject 护理项目
     * @return 结果
     */
    public int insertNursingProject(NursingProject nursingProject);

    /**
     * 修改护理项目
     *
     * @param nursingProject 护理项目
     * @return 结果
     */
    public int updateNursingProject(NursingProject nursingProject);

    /**
     * 批量删除护理项目
     *
     * @param ids 需要删除的护理项目主键集合
     * @return 结果
     */
    public int deleteNursingProjectByIds(Long[] ids);

    /**
     * 查询选择器所需的全部护理项目，保留停用项目供回显。
     *
     * @return 带项目名称、字符串编号和启用状态的选项列表
     */
    List<NursingProjectVo> selectAll();
}
