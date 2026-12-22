package com.zzyl.nursing.controller;

import java.util.List;
import org.springframework.validation.annotation.Validated;
import javax.servlet.http.HttpServletResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.zzyl.nursing.vo.NursingPlanVo;
import com.zzyl.nursing.dto.NursingPlanDto;
import com.zzyl.common.annotation.Log;
import com.zzyl.common.core.controller.BaseController;
import com.zzyl.common.core.domain.AjaxResult;
import com.zzyl.common.enums.BusinessType;
import com.zzyl.nursing.domain.NursingPlan;
import com.zzyl.nursing.service.INursingPlanService;
import com.zzyl.common.utils.poi.ExcelUtil;
import com.zzyl.common.core.page.TableDataInfo;

/**
 * 护理计划Controller
 *
 * @author zzyl
 * @date 2026-12-22
 */
@RestController
@RequestMapping("/nursing/plan")
public class NursingPlanController extends BaseController
{
    private final INursingPlanService nursingPlanService;

    public NursingPlanController(INursingPlanService nursingPlanService)
    {
        this.nursingPlanService = nursingPlanService;
    }

    /**
     * 查询护理计划列表
     */
    @PreAuthorize("@ss.hasPermi('nursing:plan:list')")
    @GetMapping("/list")
    public TableDataInfo list(NursingPlan nursingPlan,
            @RequestParam(required = false) String name)
    {
        if (nursingPlan.getPlanName() == null) nursingPlan.setPlanName(name);
        // 读取 pageNum 和 pageSize，让下一次列表查询由 PageHelper 分页。
        startPage();
        List<NursingPlan> list = nursingPlanService.selectNursingPlanList(nursingPlan);
        return getDataTable(list);
    }

    /**
     * 导出护理计划列表
     */
    @PreAuthorize("@ss.hasPermi('nursing:plan:export')")
    @Log(title = "护理计划", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, NursingPlan nursingPlan)
    {
        List<NursingPlan> list = nursingPlanService.selectNursingPlanList(nursingPlan);
        ExcelUtil<NursingPlan> util = new ExcelUtil<NursingPlan>(NursingPlan.class);
        util.exportExcel(response, list, "护理计划数据");
    }

    /**
     * 获取护理计划详细信息
     */
    @PreAuthorize("@ss.hasPermi('nursing:plan:query')")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id)
    {
        NursingPlan item = nursingPlanService.selectNursingPlanById(id);
        return item == null ? error("护理计划不存在") : success(new NursingPlanVo(item));
    }

    /**
     * 新增护理计划
     */
    @PreAuthorize("@ss.hasPermi('nursing:plan:add')")
    @Log(title = "护理计划", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@Validated @RequestBody NursingPlanDto dto)
    {
        NursingPlan nursingPlan = dto.toPlan();
        nursingPlan.setCreateBy(getUserId().toString());
        return toAjax(nursingPlanService.insertNursingPlan(nursingPlan));
    }

    /**
     * 修改护理计划
     */
    @PreAuthorize("@ss.hasPermi('nursing:plan:edit')")
    @Log(title = "护理计划", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@Validated @RequestBody NursingPlanDto dto)
    {
        NursingPlan nursingPlan = dto.toPlan();
        if (nursingPlan.getId() == null)
        {
            return error("请选择要修改的护理计划");
        }
        nursingPlan.setUpdateBy(getUserId().toString());
        return toAjax(nursingPlanService.updateNursingPlan(nursingPlan));
    }

    /**
     * 删除护理计划
     */
    @PreAuthorize("@ss.hasPermi('nursing:plan:remove')")
    @Log(title = "护理计划", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable("ids") Long[] ids)
    {
        return toAjax(nursingPlanService.deleteNursingPlanByIds(ids));
    }

    /** 只返回选择护理项目所需的字段。 */
    @PreAuthorize("@ss.hasAnyPermi('nursing:plan:add,nursing:plan:edit')")
    @GetMapping("/projectOptions")
    public AjaxResult projectOptions()
    {
        return success(nursingPlanService.selectProjectOptions());
    }

    @GetMapping("/all")
    @PreAuthorize("@ss.hasAnyPermi('nursing:plan:list,nursing:level:list,nursing:level:add,nursing:level:edit')")
    public AjaxResult all()
    {
        return success(nursingPlanService.selectAllPlans());
    }
}
