package com.zzyl.nursing.controller;

import com.zzyl.common.annotation.Log;
import com.zzyl.common.core.controller.BaseController;
import com.zzyl.common.core.domain.AjaxResult;
import com.zzyl.common.core.page.TableDataInfo;
import com.zzyl.common.enums.BusinessType;
import com.zzyl.nursing.dto.HealthAssessmentDto;
import com.zzyl.nursing.service.IHealthAssessmentService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import javax.validation.Valid;
import org.springframework.dao.DataAccessException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 接收体检报告和评估申请，提供评估列表与报告详情。
 *
 * @author zzyl
 */
@Api(tags = "健康评估")
@RestController
@RequestMapping("/nursing/healthAssessment")
public class HealthAssessmentController extends BaseController
{
    private final IHealthAssessmentService service;

    public HealthAssessmentController(IHealthAssessmentService service)
    {
        this.service = service;
    }

    @PreAuthorize("@ss.hasPermi('nursing:healthAssessment:list')")
    @ApiOperation("分页查询健康评估")
    @GetMapping("/list")
    public TableDataInfo list(String elderName, String riskLevel, Integer admissionStatus)
    {
        startPage();
        return getDataTable(service.list(elderName, riskLevel, admissionStatus));
    }

    @PreAuthorize("@ss.hasPermi('nursing:healthAssessment:query')")
    @ApiOperation("查看评估报告")
    @GetMapping("/{id}")
    public AjaxResult detail(@PathVariable("id") Long id)
    {
        return success(service.detail(id));
    }

    @PreAuthorize("@ss.hasPermi('nursing:healthAssessment:add')")
    @ApiOperation("上传并解析体检报告")
    @PostMapping(value = "/upload", consumes = "multipart/form-data")
    public AjaxResult upload(@RequestParam("file") MultipartFile file, @RequestParam("idCardNo") String idCardNo)
    {
        return success().put("url", service.upload(file, idCardNo, getUserId()));
    }

    @PreAuthorize("@ss.hasPermi('nursing:healthAssessment:add')")
    @Log(title = "健康评估", businessType = BusinessType.INSERT,
            isSaveRequestData = false, isSaveResponseData = false)
    @ApiOperation("发起智能评估并返回记录编号")
    @PostMapping
    public AjaxResult add(@Valid @RequestBody HealthAssessmentDto form)
    {
        return success(service.assess(form, getUserId(), getUsername()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public AjaxResult invalidForm(MethodArgumentNotValidException error)
    {
        return error(error.getBindingResult().getAllErrors().get(0).getDefaultMessage());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public AjaxResult unreadableForm()
    {
        return error("请检查评估资料格式");
    }

    @ExceptionHandler(DataAccessException.class)
    public AjaxResult unavailable()
    {
        return error("评估数据暂时不可用，请稍后重试");
    }
}
