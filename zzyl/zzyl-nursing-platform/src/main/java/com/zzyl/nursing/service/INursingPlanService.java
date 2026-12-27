package com.zzyl.nursing.service;

import java.util.List;
import com.baomidou.mybatisplus.extension.service.IService;
import com.zzyl.nursing.domain.NursingOption;
import com.zzyl.nursing.domain.NursingPlan;

/**
 * 护理计划Service接口
 *
 * @author zzyl
 * @date 2026-12-22
 */
public interface INursingPlanService extends IService<NursingPlan>
{
    /**
     * 查询护理计划
     *
     * @param id 护理计划主键
     * @return 护理计划
     */
    public NursingPlan selectNursingPlanById(Long id);

    /**
     * 查询护理计划列表
     *
     * @param nursingPlan 护理计划
     * @return 护理计划集合
     */
    public List<NursingPlan> selectNursingPlanList(NursingPlan nursingPlan);

    /**
     * 新增护理计划
     *
     * @param nursingPlan 护理计划
     * @return 结果
     */
    public int insertNursingPlan(NursingPlan nursingPlan);

    /**
     * 修改护理计划
     *
     * @param nursingPlan 护理计划
     * @return 结果
     */
    public int updateNursingPlan(NursingPlan nursingPlan);

    /**
     * 批量删除护理计划
     *
     * @param ids 需要删除的护理计划主键集合
     * @return 结果
     */
    public int deleteNursingPlanByIds(Long[] ids);

    /**
     * 查询编排护理计划时使用的项目选项。
     *
     * @return 按项目顺序排列的编号、名称和启用状态
     */
    List<NursingOption> selectProjectOptions();

    /**
     * 查询全部护理计划及其等级绑定关系。
     *
     * @return 按排序号和计划编号排列的计划列表
     */
    List<NursingPlan> selectAllPlans();
}
