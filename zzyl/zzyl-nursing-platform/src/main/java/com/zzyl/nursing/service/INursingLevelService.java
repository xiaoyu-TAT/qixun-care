package com.zzyl.nursing.service;

import java.util.List;
import com.baomidou.mybatisplus.extension.service.IService;
import com.zzyl.nursing.domain.NursingOption;
import com.zzyl.nursing.domain.NursingLevel;

/**
 * 护理等级Service接口
 *
 * @author zzyl
 * @date 2026-12-22
 */
public interface INursingLevelService extends IService<NursingLevel>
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
     * 入住办理使用的全部启用等级，不影响分页和导出。
     *
     * @return 可选护理等级及对应护理费
     */
    List<NursingLevel> selectEnabledLevels();

    /**
     * 新增护理等级
     *
     * @param nursingLevel 护理等级
     * @return 结果
     */
    public int insertNursingLevel(NursingLevel nursingLevel);

    /**
     * 修改护理等级
     *
     * @param nursingLevel 护理等级
     * @return 结果
     */
    public int updateNursingLevel(NursingLevel nursingLevel);

    /**
     * 批量删除护理等级
     *
     * @param ids 需要删除的护理等级主键集合
     * @return 结果
     */
    public int deleteNursingLevelByIds(Long[] ids);

    /**
     * 查询编辑护理等级时可供选择和回显的计划。
     *
     * @return 含启用状态和已绑定等级编号的计划选项
     */
    List<NursingOption> selectPlanOptions();
}
