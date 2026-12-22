package com.zzyl.nursing.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Param;
import com.zzyl.nursing.domain.NursingOption;
import com.zzyl.nursing.domain.NursingPlan;
import com.zzyl.nursing.domain.NursingProjectPlan;

/**
 * 护理计划Mapper接口
 *
 * @author zzyl
 * @date 2026-12-22
 */
public interface NursingPlanMapper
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
     * @param ids 需要删除的数据主键集合
     * @return 结果
     */
    public int deleteNursingPlanByIds(Long[] ids);

    /** 保留仍在计划中的项目，以免覆盖其创建记录。 */
    int deleteRemovedProjects(@Param("planId") Long planId, @Param("items") List<NursingProjectPlan> items);

    int saveProjects(@Param("planId") Long planId, @Param("items") List<NursingProjectPlan> items,
                     @Param("operator") String operator);

    List<NursingOption> selectProjectOptions();

    List<NursingPlan> selectAllPlans();
}
