package com.zzyl.nursing.controller;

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
import org.springframework.web.bind.annotation.RestController;
import com.zzyl.common.annotation.Log;
import com.zzyl.common.core.controller.BaseController;
import com.zzyl.common.core.domain.AjaxResult;
import com.zzyl.common.core.page.TableDataInfo;
import com.zzyl.common.enums.BusinessType;
import com.zzyl.nursing.dto.CheckInApplyDto;
import com.zzyl.nursing.service.ICheckInService;

@RestController
@RequestMapping("/nursing/checkIn")
public class CheckInController extends BaseController
{
    private final ICheckInService service;

    public CheckInController(ICheckInService service)
    {
        this.service = service;
    }

    @PreAuthorize("@ss.hasPermi('nursing:checkIn:list')")
    @GetMapping({"/pageQuery", "/list"})
    public TableDataInfo pageQuery(String elderName, String idNumber)
    {
        startPage();
        return getDataTable(service.pageQuery(elderName, idNumber));
    }

    @PreAuthorize("@ss.hasPermi('nursing:checkIn:add')")
    @Log(title = "入住办理", businessType = BusinessType.INSERT,
            isSaveRequestData = false, isSaveResponseData = false)
    @PostMapping("/apply")
    public AjaxResult apply(@Valid @RequestBody CheckInApplyDto form)
    {
        return toAjax(service.apply(form, getUsername()));
    }

    @PreAuthorize("@ss.hasPermi('nursing:checkIn:query')")
    @GetMapping("/detail/{id}")
    public AjaxResult detail(@PathVariable("id") Long id)
    {
        return success(service.detail(id));
    }

    @PreAuthorize("@ss.hasPermi('nursing:checkIn:query')")
    @GetMapping("/bed/{bedId}")
    public AjaxResult byBed(@PathVariable("bedId") Long bedId)
    {
        return success(service.activeByBed(bedId));
    }

    // 避免记录含身份证号、电话和证件引用的错误入参。
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public AjaxResult invalidForm(MethodArgumentNotValidException error)
    {
        return error(error.getBindingResult().getAllErrors().get(0).getDefaultMessage());
    }

    @ExceptionHandler(DataAccessException.class)
    public AjaxResult unavailable()
    {
        return error("入住信息暂时无法读取，请稍后重试");
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public AjaxResult unreadableForm()
    {
        return error("请检查入住资料格式，入住、计费和签约时间应精确到秒");
    }
}
