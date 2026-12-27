package com.zzyl.nursing.controller;

import java.util.List;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import javax.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import com.zzyl.nursing.care.CareSchedule;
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
import com.zzyl.common.core.domain.ApiResult;
import com.zzyl.common.enums.BusinessType;
import com.zzyl.nursing.domain.NursingPlan;
import com.zzyl.nursing.service.INursingPlanService;
import com.zzyl.common.utils.poi.ExcelUtil;
import com.zzyl.common.core.page.TableDataInfo;
import com.zzyl.nursing.domain.NursingOption;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiImplicitParam;
import io.swagger.annotations.ApiImplicitParams;
import io.swagger.annotations.ApiOperation;
import io.swagger.annotations.ApiParam;

/**
 * 护理计划Controller
 *
 * @author zzyl
 * @date 2026-12-22
 */
@Api(tags = "护理计划管理")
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
    @ApiOperation("分页查询护理计划列表")
    @PreAuthorize("@ss.hasPermi('nursing:plan:list')")
    @GetMapping("/list")
    @ApiImplicitParams({
        @ApiImplicitParam(name = "pageNum", value = "页码", paramType = "query", dataTypeClass = Integer.class),
        @ApiImplicitParam(name = "pageSize", value = "每页条数", paramType = "query", dataTypeClass = Integer.class)
    })
    public TableDataInfo<NursingPlan> list(@ApiParam("计划名称、排序号和启用状态") NursingPlan nursingPlan,
            @ApiParam("未指定 planName 时使用的计划名称") @RequestParam(required = false) String name)
    {
        if (nursingPlan.getPlanName() == null)
        {
            nursingPlan.setPlanName(name);
        }
        // 读取 pageNum 和 pageSize，让下一次列表查询由 PageHelper 分页。
        startPage();
        List<NursingPlan> list = nursingPlanService.selectNursingPlanList(nursingPlan);
        return getDataTable(list);
    }

    /**
     * 导出护理计划列表
     */
    @ApiOperation("导出护理计划列表")
    @PreAuthorize("@ss.hasPermi('nursing:plan:export')")
    @Log(title = "护理计划", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(@ApiParam("护理计划 Excel 文件响应") HttpServletResponse response,
            @ApiParam("计划名称、排序号和启用状态") NursingPlan nursingPlan)
    {
        List<NursingPlan> list = nursingPlanService.selectNursingPlanList(nursingPlan);
        ExcelUtil<NursingPlan> util = new ExcelUtil<NursingPlan>(NursingPlan.class);
        util.exportExcel(response, list, "护理计划数据");
    }

    /**
     * 获取护理计划详细信息
     */
    @ApiOperation("查询护理计划及项目执行明细")
    @PreAuthorize("@ss.hasPermi('nursing:plan:query')")
    @GetMapping(value = "/{id}")
    public ApiResult<NursingPlanVo> getInfo(@ApiParam("护理计划ID") @PathVariable("id") Long id)
    {
        NursingPlan item = nursingPlanService.selectNursingPlanById(id);
        return item == null ? ApiResult.fail("护理计划不存在") : ApiResult.ok(new NursingPlanVo(item));
    }

    /**
     * 新增护理计划
     */
    @ApiOperation("新增护理计划")
    @PreAuthorize("@ss.hasPermi('nursing:plan:add')")
    @Log(title = "护理计划", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@ApiParam("护理计划及项目执行明细") @Validated(NursingPlanDto.Add.class) @RequestBody NursingPlanDto dto)
    {
        NursingPlan nursingPlan = dto.toPlan();
        return toAjax(nursingPlanService.insertNursingPlan(nursingPlan));
    }

    /**
     * 修改护理计划
     */
    @ApiOperation("修改护理计划")
    @PreAuthorize("@ss.hasPermi('nursing:plan:edit')")
    @Log(title = "护理计划", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@ApiParam("含计划ID的护理计划及项目执行明细") @Validated @RequestBody NursingPlanDto dto)
    {
        NursingPlan nursingPlan = dto.toPlan();
        if (nursingPlan.getId() == null)
        {
            return error("请选择要修改的护理计划");
        }
        return toAjax(nursingPlanService.updateNursingPlan(nursingPlan));
    }

    /**
     * 删除护理计划
     */
    @ApiOperation("删除护理计划")
    @PreAuthorize("@ss.hasPermi('nursing:plan:remove')")
    @Log(title = "护理计划", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@ApiParam("护理计划ID，多个ID用英文逗号分隔") @PathVariable("ids") Long[] ids)
    {
        return toAjax(nursingPlanService.deleteNursingPlanByIds(ids));
    }

    /** 只返回选择护理项目所需的字段。 */
    @ApiOperation("查询护理计划的项目选项")
    @PreAuthorize("@ss.hasAnyPermi('nursing:plan:add,nursing:plan:edit')")
    @GetMapping("/projectOptions")
    public ApiResult<List<NursingOption>> projectOptions()
    {
        return ApiResult.ok(nursingPlanService.selectProjectOptions());
    }

    @Getter
    @Setter
    public static class PreviewRequest
    {
        private LocalDate referenceDay;
        private Integer executeCycle;
        private Integer executeFrequency;
        @Size(max = 50, message = "请将执行时间缩短到 50 个字符以内。")
        private String executeTime;
    }

    @ApiOperation("预览护理项目三天排期和下次执行时间")
    @PreAuthorize("@ss.hasAnyPermi('nursing:plan:add,nursing:plan:edit')")
    @PostMapping("/preview")
    public ApiResult<CareSchedule.Preview> preview(@Validated @RequestBody PreviewRequest request)
    {
        LocalDateTime now = LocalDateTime.now(ZoneId.of("Asia/Shanghai"));
        LocalDate anchor = request.getReferenceDay() == null ? now.toLocalDate() : request.getReferenceDay();
        return ApiResult.ok(CareSchedule.preview(anchor, now, request.getExecuteCycle(),
            request.getExecuteFrequency(), request.getExecuteTime()));
    }

    @ApiOperation("查询全部护理计划及关联的等级ID")
    @GetMapping("/all")
    @PreAuthorize("@ss.hasAnyPermi('nursing:plan:list,nursing:level:list,nursing:level:add,nursing:level:edit')")
    public ApiResult<List<NursingPlan>> all()
    {
        return ApiResult.ok(nursingPlanService.selectAllPlans());
    }
}
