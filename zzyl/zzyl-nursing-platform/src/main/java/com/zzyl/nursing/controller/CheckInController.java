package com.zzyl.nursing.controller;

import javax.validation.Valid;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;
import lombok.Data;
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
import com.zzyl.common.core.domain.ApiResult;
import com.zzyl.common.core.page.TableDataInfo;
import com.zzyl.common.enums.BusinessType;
import com.zzyl.nursing.dto.CheckInApplyDto;
import com.zzyl.nursing.service.ICheckInService;
import com.zzyl.nursing.vo.CheckInDetailVo;
import com.zzyl.nursing.vo.CheckInPrivacy;
import com.zzyl.nursing.vo.CheckInListVo;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiImplicitParam;
import io.swagger.annotations.ApiImplicitParams;
import io.swagger.annotations.ApiOperation;
import io.swagger.annotations.ApiParam;

/**
 * 办理入住并按查看权限分别提供脱敏详情和完整资料。
 *
 * @author zzyl
 */
@Api(tags = "入住办理")
@RestController
@RequestMapping("/nursing/checkIn")
public class CheckInController extends BaseController
{
    private final ICheckInService service;

    public CheckInController(ICheckInService service)
    {
        this.service = service;
    }

    @ApiOperation("分页查询在住老人记录")
    @PreAuthorize("@ss.hasPermi('nursing:checkIn:list')")
    @GetMapping({"/pageQuery", "/list"})
    @ApiImplicitParams({
        @ApiImplicitParam(name = "pageNum", value = "页码", paramType = "query", dataTypeClass = Integer.class),
        @ApiImplicitParam(name = "pageSize", value = "每页条数", paramType = "query", dataTypeClass = Integer.class)
    })
    public TableDataInfo<CheckInListVo> pageQuery(@ApiParam("老人姓名，支持模糊查询") String elderName,
            @ApiParam("老人身份证号，精确匹配") String idNumber)
    {
        startPage();
        return getDataTable(service.pageQuery(elderName, idNumber));
    }

    @ApiOperation("办理入住")
    @PreAuthorize("@ss.hasPermi('nursing:checkIn:add')")
    @Log(title = "入住办理", businessType = BusinessType.INSERT,
            isSaveRequestData = false, isSaveResponseData = false)
    @PostMapping("/apply")
    public AjaxResult apply(@ApiParam("老人、家属、入住配置及签约信息") @Valid @RequestBody CheckInApplyDto form)
    {
        return toAjax(service.apply(form, getUsername()));
    }

    @Data
    public static class Search
    {
        @Size(max = 50, message = "老人姓名最多 50 个字，请检查后重试。")
        private String elderName;
        @Size(max = 18, message = "请核对证件号码后重试。")
        private String idNumber;
        @Pattern(regexp = "OPEN|ACTIVE|RESERVED|EXPIRED|TERMINATED|REVIEW|CLOSED|DUE30|DUE7",
                message = "请选择有效的入住状态。")
        private String scope;
    }

    @ApiOperation("通过请求体提交查询条件，避免证件号出现在地址栏和访问日志中")
    @PreAuthorize("@ss.hasPermi('nursing:checkIn:list')")
    @PostMapping("/search")
    public TableDataInfo<CheckInListVo> search(@Valid @RequestBody Search query)
    {
        if (query.getScope() == null)
        {
            return pageQuery(query.getElderName(), query.getIdNumber());
        }
        startPage();
        return getDataTable(service.search(query.getElderName(), query.getIdNumber(), query.getScope()));
    }

    @ApiOperation("查询入住详情")
    @PreAuthorize("@ss.hasPermi('nursing:checkIn:query')")
    @GetMapping("/detail/{id}")
    public ApiResult<CheckInDetailVo> detail(@ApiParam("入住记录ID") @PathVariable("id") Long id)
    {
        return ApiResult.ok(CheckInPrivacy.masked(service.detail(id)));
    }

    @ApiOperation("按床位查询当前入住详情")
    @PreAuthorize("@ss.hasPermi('nursing:checkIn:query')")
    @GetMapping("/bed/{bedId}")
    public ApiResult<CheckInDetailVo> byBed(@ApiParam("床位ID") @PathVariable("bedId") Long bedId)
    {
        return ApiResult.ok(CheckInPrivacy.masked(service.activeByBed(bedId)));
    }

    @ApiOperation("核对完整入住资料")
    @PreAuthorize("@ss.hasPermi('nursing:checkIn:query') and @ss.hasPermi('nursing:checkIn:sensitive')")
    @Log(title = "查看完整入住资料", isSaveRequestData = false, isSaveResponseData = false)
    @GetMapping("/detail/{id}/sensitive")
    public ApiResult<CheckInDetailVo> sensitive(@PathVariable("id") Long id)
    {
        return ApiResult.ok(service.detail(id));
    }

    /** 避免记录含身份证号、电话和证件引用的错误入参。 */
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
