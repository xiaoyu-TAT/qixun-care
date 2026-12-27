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

    /**
     * 锁定护理计划并联查项目明细，供修改前核对原计划。
     *
     * @param id 护理计划主键
     * @return 带项目执行设置的计划，记录不存在时返回 {@code null}
     */
    NursingPlan lockPlanDetail(Long id);

    /**
     * 查询护理计划列表
     *
     * @param nursingPlan 护理计划
     * @return 护理计划集合
     */
    public List<NursingPlan> selectNursingPlanList(NursingPlan nursingPlan);

    /**
     * 保留仍在计划中的项目，以免覆盖其创建记录。
     *
     * @param planId 护理计划主键
     * @param items 需要保留的项目明细，空列表表示移除全部项目
     * @return 从计划中移除的项目条数
     */
    int deleteRemovedProjects(@Param("planId") Long planId, @Param("items") List<NursingProjectPlan> items);

    /**
     * 批量新增计划项目，对已关联项目更新执行周期、频次、时间及备注。
     *
     * @param planId 护理计划主键
     * @param items 待保存的非空项目明细列表
     * @param operator 新增或修改明细的操作人
     * @return 数据库报告的插入及更新影响行数
     */
    int saveProjects(@Param("planId") Long planId, @Param("items") List<NursingProjectPlan> items,
                     @Param("operator") String operator);

    /**
     * 按项目排序号和主键查询计划编辑所需的护理项目。
     *
     * @return 带有启用状态的项目选项
     */
    List<NursingOption> selectProjectOptions();

    /**
     * 联查全部护理计划及其关联的护理等级，不展开项目明细。
     *
     * @return 按计划排序号和主键排列的计划列表
     */
    List<NursingPlan> selectAllPlans();
}
