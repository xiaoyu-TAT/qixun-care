package com.zzyl.nursing.controller;

import com.zzyl.common.annotation.Log;
import com.zzyl.common.core.controller.BaseController;
import com.zzyl.common.core.domain.AjaxResult;
import com.zzyl.common.core.domain.ApiResult;
import com.zzyl.common.enums.BusinessType;
import com.zzyl.nursing.dto.AbstractStayChange;
import com.zzyl.nursing.service.StayLifecycleService;
import com.zzyl.nursing.vo.StayTimeline;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import javax.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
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

/**
 * 查询入住变更记录，分别校验续签、换床和退住所需的操作权限。
 *
 * @author zzyl
 */
@Api(tags = "入住变更")
@RestController
@RequestMapping("/nursing/checkIn/{id}")
@RequiredArgsConstructor
public class StayLifecycleController extends BaseController
{
    private final StayLifecycleService service;

    @ApiOperation("本次入住的合同与变更记录")
    @PreAuthorize("@ss.hasPermi('nursing:checkIn:query')")
    @GetMapping("/timeline")
    public ApiResult<StayTimeline> timeline(@PathVariable("id") Long id)
    {
        return ApiResult.ok(service.timeline(id));
    }

    @ApiOperation("核对待执行任务、未结订单和报警")
    @PreAuthorize("@ss.hasPermi('nursing:checkIn:query') and @ss.hasPermi('nursing:checkIn:checkout')")
    @GetMapping("/review")
    public ApiResult<StayTimeline.Review> review(@PathVariable("id") Long id)
    {
        return ApiResult.ok(service.review(id));
    }

    @ApiOperation("续签并延长入住及计费期限")
    @PreAuthorize("@ss.hasPermi('nursing:checkIn:query') and @ss.hasPermi('nursing:checkIn:renew') and @ss.hasPermi('nursing:checkIn:add')")
    @Log(title = "入住续签", businessType = BusinessType.UPDATE, isSaveRequestData = false, isSaveResponseData = false)
    @PostMapping("/renew")
    public AjaxResult renew(@PathVariable("id") Long id, @Valid @RequestBody AbstractStayChange.Renew form)
    {
        return toAjax(service.renew(id, form, getUsername()));
    }

    @ApiOperation("更换床位并更新床位费")
    @PreAuthorize("@ss.hasPermi('nursing:checkIn:query') and @ss.hasPermi('nursing:checkIn:move')")
    @Log(title = "办理换床", businessType = BusinessType.UPDATE, isSaveRequestData = false, isSaveResponseData = false)
    @PostMapping("/move")
    public AjaxResult move(@PathVariable("id") Long id, @Valid @RequestBody AbstractStayChange.Move form)
    {
        return toAjax(service.move(id, form, getUsername()));
    }

    @ApiOperation("确认退住并释放床位")
    @PreAuthorize("@ss.hasPermi('nursing:checkIn:query') and @ss.hasPermi('nursing:checkIn:checkout')")
    @Log(title = "办理退住", businessType = BusinessType.UPDATE, isSaveRequestData = false, isSaveResponseData = false)
    @PostMapping("/checkout")
    public AjaxResult checkout(@PathVariable("id") Long id, @Valid @RequestBody AbstractStayChange.Checkout form)
    {
        return toAjax(service.checkout(id, form, getUsername()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public AjaxResult invalid(MethodArgumentNotValidException error)
    {
        return error(error.getBindingResult().getAllErrors().get(0).getDefaultMessage());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public AjaxResult unreadable()
    {
        return error("请核对入住资料，日期和时间应精确到秒。");
    }

    @ExceptionHandler({ConcurrencyFailureException.class, DuplicateKeyException.class})
    public AjaxResult conflict()
    {
        return error("入住或床位信息正在变更，请刷新后重试。");
    }

    @ExceptionHandler(DataAccessException.class)
    public AjaxResult unavailable()
    {
        return error("入住服务暂时不可用，请稍后重试。若问题持续，请联系管理员。");
    }
}
