package com.zzyl.nursing.mapper;

import java.util.List;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.zzyl.nursing.domain.NursingOption;
import com.zzyl.nursing.domain.NursingLevel;

/**
 * 护理等级Mapper接口
 *
 * @author zzyl
 * @date 2026-12-22
 */
public interface NursingLevelMapper extends BaseMapper<NursingLevel>
{
    /**
     * 查询护理等级
     *
     * @param id 护理等级主键
     * @return 护理等级
     */
    public NursingLevel selectNursingLevelById(Long id);

    /**
     * 查询护理等级列表
     *
     * @param nursingLevel 护理等级
     * @return 护理等级集合
     */
    public List<NursingLevel> selectNursingLevelList(NursingLevel nursingLevel);

    /**
     * 查询护理等级可选的计划及其现有关联，保留停用状态供编辑时识别。
     *
     * @return 按计划顺序排列的选项，包含启用状态及已关联的护理等级编号
     */
    List<NursingOption> selectPlanOptions();
}
