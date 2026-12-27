package com.zzyl.nursing.vo;

import java.util.List;
import java.util.stream.Collectors;
import org.springframework.beans.BeanUtils;
import com.zzyl.nursing.domain.NursingPlan;
import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;

/**
 * 详情保留生成器使用的旧字段，同时按接口文档输出 projectPlans。
 *
 * @author zzyl
 */
@ApiModel("护理计划详情")
public class NursingPlanVo extends NursingPlan
{
    private static final long serialVersionUID = 1L;

    public NursingPlanVo(NursingPlan plan)
    {
        BeanUtils.copyProperties(plan, this);
    }

    @ApiModelProperty("护理项目执行明细列表")
    public List<NursingProjectPlanVo> getProjectPlans()
    {
        return getNursingProjectPlanList() == null ? List.of() : getNursingProjectPlanList().stream()
                .map(NursingProjectPlanVo::new).collect(Collectors.toList());
    }
}
