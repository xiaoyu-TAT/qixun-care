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
import com.zzyl.common.core.domain.ApiResult;
import com.zzyl.common.enums.BusinessType;
import com.zzyl.nursing.domain.NursingProject;
import com.zzyl.nursing.service.INursingProjectService;
import com.zzyl.common.utils.poi.ExcelUtil;
import com.zzyl.common.core.page.TableDataInfo;
import com.zzyl.nursing.vo.NursingProjectVo;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiImplicitParam;
import io.swagger.annotations.ApiImplicitParams;
import io.swagger.annotations.ApiOperation;
import io.swagger.annotations.ApiParam;

/**
 * 护理项目Controller
 *
 * @author zzyl
 * @date 2026-12-22
 */
@Api(tags = "护理项目管理")
@RestController
@RequestMapping("/nursing/project")
public class NursingProjectController extends BaseController
{
    private final INursingProjectService nursingProjectService;

    public NursingProjectController(INursingProjectService nursingProjectService)
    {
        this.nursingProjectService = nursingProjectService;
    }

    /**
     * 查询护理项目列表
     */
    @ApiOperation("分页查询护理项目列表")
    @PreAuthorize("@ss.hasPermi('nursing:project:list')")
    @GetMapping("/list")
    @ApiImplicitParams({
        @ApiImplicitParam(name = "pageNum", value = "页码", paramType = "query", dataTypeClass = Integer.class),
        @ApiImplicitParam(name = "pageSize", value = "每页条数", paramType = "query", dataTypeClass = Integer.class)
    })
    public TableDataInfo<NursingProject> list(@ApiParam("项目名称和启用状态") NursingProject nursingProject)
    {
        // 读取 pageNum 和 pageSize，让下一次列表查询由 PageHelper 分页。
        startPage();
        List<NursingProject> list = nursingProjectService.selectNursingProjectList(nursingProject);
        return getDataTable(list);
    }

    /**
     * 导出护理项目列表
     */
    @ApiOperation("导出护理项目列表")
    @PreAuthorize("@ss.hasPermi('nursing:project:export')")
    @Log(title = "护理项目", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(@ApiParam("护理项目 Excel 文件响应") HttpServletResponse response,
            @ApiParam("项目名称和启用状态") NursingProject nursingProject)
    {
        List<NursingProject> list = nursingProjectService.selectNursingProjectList(nursingProject);
        ExcelUtil<NursingProject> util = new ExcelUtil<NursingProject>(NursingProject.class);
        util.exportExcel(response, list, "护理项目数据");
    }

    /**
     * 获取护理项目详细信息
     */
    @ApiOperation("查询护理项目详情")
    @PreAuthorize("@ss.hasPermi('nursing:project:query')")
    @GetMapping(value = "/{id}")
    public ApiResult<NursingProject> getInfo(@ApiParam("护理项目ID") @PathVariable("id") Long id)
    {
        NursingProject item = nursingProjectService.selectNursingProjectById(id);
        return item == null ? ApiResult.fail("护理项目不存在") : ApiResult.ok(item);
    }

    /**
     * 新增护理项目
     */
    @ApiOperation("新增护理项目")
    @PreAuthorize("@ss.hasPermi('nursing:project:add')")
    @Log(title = "护理项目", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@ApiParam("护理项目信息") @Validated @RequestBody NursingProject nursingProject)
    {
        return toAjax(nursingProjectService.insertNursingProject(nursingProject));
    }

    /**
     * 修改护理项目
     */
    @ApiOperation("修改护理项目")
    @PreAuthorize("@ss.hasPermi('nursing:project:edit')")
    @Log(title = "护理项目", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@ApiParam("含ID的护理项目信息") @Validated @RequestBody NursingProject nursingProject)
    {
        if (nursingProject.getId() == null)
        {
            return error("请选择要修改的护理项目");
        }
        return toAjax(nursingProjectService.updateNursingProject(nursingProject));
    }

    /**
     * 删除护理项目
     */
    @ApiOperation("删除护理项目")
    @PreAuthorize("@ss.hasPermi('nursing:project:remove')")
    @Log(title = "护理项目", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@ApiParam("护理项目ID，多个ID用英文逗号分隔") @PathVariable("ids") Long[] ids)
    {
        return toAjax(nursingProjectService.deleteNursingProjectByIds(ids));
    }

    @ApiOperation("查询全部护理项目选项")
    @GetMapping("/all")
    @PreAuthorize("@ss.hasAnyPermi('nursing:project:list,nursing:plan:add,nursing:plan:edit')")
    public ApiResult<List<NursingProjectVo>> all()
    {
        return ApiResult.ok(nursingProjectService.selectAll());
    }
}
