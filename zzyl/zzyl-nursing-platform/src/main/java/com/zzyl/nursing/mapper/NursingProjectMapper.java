package com.zzyl.nursing.mapper;

import java.util.List;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.zzyl.nursing.vo.NursingProjectVo;
import com.zzyl.nursing.domain.NursingProject;

/**
 * 护理项目Mapper接口
 *
 * @author zzyl
 * @date 2026-12-22
 */
public interface NursingProjectMapper extends BaseMapper<NursingProject>
{
    /**
     * 查询护理项目列表
     *
     * @param nursingProject 护理项目
     * @return 护理项目集合
     */
    public List<NursingProject> selectNursingProjectList(NursingProject nursingProject);

    /**
     * 按项目排序号和主键查询全部护理项目选项。
     *
     * @return 包含项目名称、字符串形式的项目编号和启用状态的选项列表
     */
    List<NursingProjectVo> selectAll();
}
