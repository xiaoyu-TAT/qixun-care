package com.zzyl.nursing.archive;

import com.zzyl.common.core.controller.BaseController;
import com.zzyl.common.core.domain.AjaxResult;
import com.zzyl.common.core.page.TableDataInfo;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.archive.mapper.ArchiveMapper;
import com.zzyl.nursing.booking.BookingPage;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import javax.servlet.http.HttpServletResponse;
import javax.validation.Valid;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.BindException;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * 按栏目权限提供长者入住、照护与健康档案查询。
 *
 * @author zzyl
 */
@Api(tags = "长者照护档案")
@RestController
@RequestMapping(value = "/nursing/archive", produces = "application/json")
@RequiredArgsConstructor
public class ArchiveController extends BaseController
{
    private static final String LIST = "@ss.hasPermi('nursing:archive:list') and @ss.hasPermi('nursing:checkIn:list')";
    private static final String DETAIL = LIST + " and @ss.hasPermi('nursing:checkIn:query')";
    private static final String CARE = LIST + " and @ss.hasPermi('nursing:care:list')";
    private static final String ALERT = LIST + " and @ss.hasPermi('nursing:alertData:list')";
    private final ArchiveService service;

    @ModelAttribute
    public void noCache(HttpServletResponse response)
    {
        response.setHeader("Cache-Control", "no-store");
    }

    @Getter
    @Setter
    public static class StateFilter
    {
        @Pattern(regexp = "ACTIVE|RESERVED|EXPIRED|TERMINATED|REVIEW|CLOSED")
        private String scope;
    }

    @Getter
    @Setter
    public static class Search extends StateFilter
    {
        @Size(max = 50)
        private String elderName;
    }

    @ApiOperation("按登记姓名查询入住记录")
    @PreAuthorize(LIST)
    @PostMapping("/search")
    public TableDataInfo<ArchiveMapper.Stay> search(@Valid @RequestBody Search input, @Validated BookingPage page)
    {
        return getDataTable(service.search(input.getElderName(), input.getScope(), page));
    }

    @ApiOperation("查询同一长者的历次入住")
    @PreAuthorize(DETAIL)
    @GetMapping("/{id}/stays")
    public TableDataInfo<ArchiveMapper.Stay> stays(@PathVariable Long id, @Validated StateFilter filter,
                                                    @Validated BookingPage page)
    {
        return getDataTable(service.stays(id, filter.getScope(), page));
    }

    @ApiOperation("查看本次登记资料和计费配置")
    @PreAuthorize(DETAIL)
    @GetMapping("/{id}/profile")
    public AjaxResult profile(@PathVariable Long id)
    {
        return success(service.profile(id));
    }

    @ApiOperation("查看本次合同概况")
    @PreAuthorize(DETAIL)
    @GetMapping("/{id}/contract")
    public AjaxResult contract(@PathVariable Long id)
    {
        return success(service.contract(id));
    }

    @ApiOperation("按入住查询续签、换床与退住记录")
    @PreAuthorize(DETAIL)
    @GetMapping("/{id}/changes")
    public TableDataInfo<ArchiveMapper.Change> changes(@PathVariable Long id, @Validated BookingPage page)
    {
        return getDataTable(service.changes(id, page));
    }

    @ApiOperation("查询可查看的护理任务")
    @PreAuthorize(CARE)
    @GetMapping("/{id}/care")
    public TableDataInfo<ArchiveMapper.Task> care(@PathVariable Long id, @Validated BookingPage page)
    {
        return getDataTable(service.care(id, page));
    }

    @ApiOperation("查询可查看的护理任务分配及交接记录")
    @PreAuthorize(CARE)
    @GetMapping("/{id}/transfers")
    public TableDataInfo<ArchiveMapper.Transfer> transfers(@PathVariable Long id, @Validated BookingPage page)
    {
        return getDataTable(service.transfers(id, page));
    }

    @ApiOperation("按有效入住和护理分工查看手表趋势")
    @PreAuthorize(CARE + " and @ss.hasPermi('nursing:insights:list')")
    @GetMapping("/{id}/watch")
    public AjaxResult watch(@PathVariable Long id, @RequestParam(defaultValue = "7") int days)
    {
        return success(service.watch(id, days));
    }

    @ApiOperation("查询本人收到的本次入住报警及处置进度")
    @PreAuthorize(ALERT)
    @GetMapping("/{id}/alerts")
    public TableDataInfo<ArchiveMapper.Alert> alerts(@PathVariable Long id, @Validated BookingPage page)
    {
        return getDataTable(service.alerts(id, false, page));
    }

    @ApiOperation("查询本人收到的未关联入住的个人报警")
    @PreAuthorize(ALERT)
    @GetMapping("/{id}/personalAlerts")
    public TableDataInfo<ArchiveMapper.Alert> personalAlerts(@PathVariable Long id, @Validated BookingPage page)
    {
        var result = getDataTable(service.alerts(id, true, page));
        result.setMsg("以下为个人报警，未关联入住，请到报警管理核对处置详情。");
        return result;
    }

    @ApiOperation("查询同一证件下的个人评估概览")
    @PreAuthorize(LIST + " and @ss.hasPermi('nursing:healthAssessment:list')")
    @GetMapping("/{id}/assessments")
    public TableDataInfo<ArchiveMapper.Assessment> assessments(@PathVariable Long id, @Validated BookingPage page)
    {
        var result = getDataTable(service.assessments(id, page));
        result.setMsg("以下为同证件的个人评估，未关联入住，请到健康评估核对。");
        return result;
    }

    @ApiOperation("查询当前仍有关联权限的订单和账单")
    @PreAuthorize(LIST + " and @ss.hasPermi('nursing:order:list')")
    @GetMapping("/{id}/orders")
    public TableDataInfo<ArchiveMapper.Order> orders(@PathVariable Long id, @Validated BookingPage page)
    {
        return getDataTable(service.orders(id, page));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public AjaxResult denied()
    {
        return AjaxResult.error(403, "你没有查看该栏目所需的权限，请联系管理员授权。");
    }

    @ExceptionHandler(ServiceException.class)
    public AjaxResult business(ServiceException error)
    {
        return AjaxResult.error(error.getCode() == null ? 500 : error.getCode(), error.getMessage());
    }

    @ExceptionHandler({BindException.class, MethodArgumentTypeMismatchException.class, HttpMessageNotReadableException.class})
    public AjaxResult invalid()
    {
        return error("请核对姓名、入住状态、编号和分页参数，姓名最多 50 个字，每页可查 1 至 100 条。");
    }

    @ExceptionHandler(Exception.class)
    public AjaxResult unavailable(Exception failure)
    {
        logger.error("S 档案查询失败，异常类型={}", failure.getClass().getSimpleName());
        return error("档案服务暂时不可用，请稍后重试。若问题持续，请联系管理员。");
    }
}
