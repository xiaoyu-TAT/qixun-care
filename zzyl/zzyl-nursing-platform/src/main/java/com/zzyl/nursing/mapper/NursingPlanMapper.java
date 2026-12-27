package com.zzyl.nursing.mapper;

import java.util.List;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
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
public interface NursingPlanMapper extends BaseMapper<NursingPlan>
{
    /**
     * 查询护理计划
     *
     * @param id 护理计划主键
     * @return 护理计划
     */
    public NursingPlan selectNursingPlanById(Long id);

    NursingPlan lockPlanDetail(Long id);

    /**
     * 查询护理计划列表
     *
     * @param nursingPlan 护理计划
     * @return 护理计划集合
     */
    public List<NursingPlan> selectNursingPlanList(NursingPlan nursingPlan);

    /** 保留仍在计划中的项目，以免覆盖其创建记录。 */
    int deleteRemovedProjects(@Param("planId") Long planId, @Param("items") List<NursingProjectPlan> items);

    int saveProjects(@Param("planId") Long planId, @Param("items") List<NursingProjectPlan> items,
                     @Param("operator") String operator);

    List<NursingOption> selectProjectOptions();

    List<NursingPlan> selectAllPlans();
}
