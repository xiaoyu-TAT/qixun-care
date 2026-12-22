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
import org.springframework.web.bind.annotation.RestController;
import com.zzyl.common.annotation.Log;
import com.zzyl.common.core.controller.BaseController;
import com.zzyl.common.core.domain.AjaxResult;
import com.zzyl.common.enums.BusinessType;
import com.zzyl.nursing.domain.NursingLevel;
import com.zzyl.nursing.service.INursingLevelService;
import com.zzyl.common.utils.poi.ExcelUtil;
import com.zzyl.common.core.page.TableDataInfo;

/**
 * 护理等级Controller
 *
 * @author zzyl
 * @date 2026-12-22
 */
@RestController
@RequestMapping("/nursing/level")
public class NursingLevelController extends BaseController
{
    private final INursingLevelService nursingLevelService;

    public NursingLevelController(INursingLevelService nursingLevelService)
    {
        this.nursingLevelService = nursingLevelService;
    }

    /**
     * 查询护理等级列表
     */
    @PreAuthorize("@ss.hasPermi('nursing:level:list')")
    @GetMapping("/list")
    public TableDataInfo list(NursingLevel nursingLevel)
    {
        // 读取 pageNum 和 pageSize，让下一次列表查询由 PageHelper 分页。
        startPage();
        List<NursingLevel> list = nursingLevelService.selectNursingLevelList(nursingLevel);
        return getDataTable(list);
    }

    /**
     * 导出护理等级列表
     */
    @PreAuthorize("@ss.hasPermi('nursing:level:export')")
    @Log(title = "护理等级", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, NursingLevel nursingLevel)
    {
        List<NursingLevel> list = nursingLevelService.selectNursingLevelList(nursingLevel);
        ExcelUtil<NursingLevel> util = new ExcelUtil<NursingLevel>(NursingLevel.class);
        util.exportExcel(response, list, "护理等级数据");
    }

    /**
     * 获取护理等级详细信息
     */
    @PreAuthorize("@ss.hasPermi('nursing:level:query')")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id)
    {
        NursingLevel item = nursingLevelService.selectNursingLevelById(id);
        return item == null ? error("护理等级不存在") : success(item);
    }

    /**
     * 新增护理等级
     */
    @PreAuthorize("@ss.hasPermi('nursing:level:add')")
    @Log(title = "护理等级", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@Validated @RequestBody NursingLevel nursingLevel)
    {
        nursingLevel.setCreateBy(getUserId().toString());
        return toAjax(nursingLevelService.insertNursingLevel(nursingLevel));
    }

    /**
     * 修改护理等级
     */
    @PreAuthorize("@ss.hasPermi('nursing:level:edit')")
    @Log(title = "护理等级", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@Validated @RequestBody NursingLevel nursingLevel)
    {
        if (nursingLevel.getId() == null)
        {
            return error("请选择要修改的护理等级");
        }
        nursingLevel.setUpdateBy(getUserId().toString());
        return toAjax(nursingLevelService.updateNursingLevel(nursingLevel));
    }

    /**
     * 删除护理等级
     */
    @PreAuthorize("@ss.hasPermi('nursing:level:remove')")
    @Log(title = "护理等级", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable("ids") Long[] ids)
    {
        return toAjax(nursingLevelService.deleteNursingLevelByIds(ids));
    }

    /** 只返回选择护理计划所需的字段。 */
    @PreAuthorize("@ss.hasAnyPermi('nursing:level:list,nursing:level:add,nursing:level:edit')")
    @GetMapping("/planOptions")
    public AjaxResult planOptions()
    {
        return success(nursingLevelService.selectPlanOptions());
    }

    @GetMapping({"/all", "/listAll"})
    @PreAuthorize("@ss.hasAnyPermi('nursing:level:list,nursing:checkIn:add')")
    public AjaxResult all()
    {
        NursingLevel enabled = new NursingLevel();
        enabled.setStatus(1);
        return success(nursingLevelService.selectNursingLevelList(enabled));
    }
}
