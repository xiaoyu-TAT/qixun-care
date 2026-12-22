package com.zzyl.nursing.vo;

import java.util.List;
import java.util.stream.Collectors;
import org.springframework.beans.BeanUtils;
import com.zzyl.nursing.domain.NursingPlan;

/** 详情保留生成器使用的旧字段，同时按接口文档输出 projectPlans。 */
public class NursingPlanVo extends NursingPlan
{
    private static final long serialVersionUID = 1L;

    public NursingPlanVo(NursingPlan plan)
    {
        BeanUtils.copyProperties(plan, this);
    }

    public List<NursingProjectPlanVo> getProjectPlans()
    {
        return getNursingProjectPlanList() == null ? List.of() : getNursingProjectPlanList().stream()
                .map(NursingProjectPlanVo::new).collect(Collectors.toList());
    }
}
