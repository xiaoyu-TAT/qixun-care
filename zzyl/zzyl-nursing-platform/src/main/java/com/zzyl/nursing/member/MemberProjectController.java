package com.zzyl.nursing.member;

import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import com.zzyl.common.core.domain.AjaxResult;
import com.zzyl.common.utils.file.AttachmentPaths;
import com.zzyl.nursing.domain.NursingProject;
import com.zzyl.nursing.service.INursingProjectService;
import com.zzyl.oss.AttachmentStorage;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import io.swagger.annotations.ApiParam;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * 访客可浏览的护理项目目录。
 *
 * @author zzyl
 */
@Api(tags = "小程序护理项目")
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/member/orders/project")
public class MemberProjectController
{
    private static final int MAX_PROJECT_PAGE_SIZE = 100;
    private static final String IMAGE_MEDIA_TYPE_PREFIX = "image/";
    /** 列表每项有六个展示字段，详情还会追加可下单标记。 */
    private static final int PROJECT_VIEW_CAPACITY = 16;

    private final INursingProjectService projects;
    private final AttachmentStorage storage;

    @ApiOperation("按名称分页查询启用的护理项目")
    @GetMapping(value = "/page", produces = MediaType.APPLICATION_JSON_VALUE)
    public AjaxResult page(@RequestParam(defaultValue = "") String name,
                           @RequestParam(defaultValue = "1") int pageNum,
                           @RequestParam(defaultValue = "10") int pageSize, HttpServletRequest request)
    {
        if (pageNum < 1 || pageSize < 1 || pageSize > MAX_PROJECT_PAGE_SIZE)
        {
            return AjaxResult.error(400, "请从第 1 页开始查询，每页选择 1 至 " + MAX_PROJECT_PAGE_SIZE + " 条。");
        }
        NursingProject query = new NursingProject();
        query.setName(name);
        query.setStatus(1);
        PageHelper.startPage(pageNum, pageSize);
        List<NursingProject> rows = projects.selectNursingProjectList(query);
        // 先保留查询的分页信息，再转换为家属可见字段。
        PageInfo<NursingProject> page = new PageInfo<>(rows);
        String base = projectBase(request);
        return AjaxResult.success().put("total", page.getTotal()).put("pages", page.getPages())
            .put("rows", rows.stream().map(item -> display(item, base, false)).collect(Collectors.toList()));
    }

    @ApiOperation("查看启用的护理项目")
    @GetMapping(value = "/{id:[0-9]+}", produces = MediaType.APPLICATION_JSON_VALUE)
    public AjaxResult detail(@PathVariable("id") Long id, HttpServletRequest request,
                             @ApiParam(hidden = true) @AuthenticationPrincipal Long member)
    {
        NursingProject item = projects.selectEnabledProjectById(id);
        if (item == null)
        {
            return AjaxResult.error(404, "该服务已下架，请返回列表选择其他服务。");
        }
        Map<String, Object> data = display(item, projectBase(request), true);
        data.put("canOrder", member != null && item.getPrice() != null && item.getPrice().signum() >= 0
            && item.getName() != null && !item.getName().isBlank());
        return AjaxResult.success(data);
    }

    @ApiOperation("查看启用项目的展示图片")
    @GetMapping("/{id:[0-9]+}/image")
    public void image(@PathVariable("id") Long id, @RequestParam(defaultValue = "false") boolean detail,
                      HttpServletResponse response) throws Exception
    {
        NursingProject item = projects.selectEnabledProjectById(id);
        if (item == null || !hasImage(item))
        {
            response.setStatus(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        String path = detail ? storage.projectDetailImage(item.getImage()) : item.getImage();
        String[] parts = path.substring(AttachmentPaths.ROOT.length()).split("/", 2);
        response.setContentType(AttachmentStorage.contentType(parts[1]));
        storage.read(parts[0], parts[1], response.getOutputStream());
    }

    private String projectBase(HttpServletRequest request)
    {
        return request.getRequestURL().toString().replaceFirst("/[^/]+/?$", "");
    }

    private boolean hasImage(NursingProject item)
    {
        return item.getImage() != null && item.getImage().matches(AttachmentPaths.PROJECT);
    }

    private Map<String, Object> display(NursingProject item, String base, boolean detail)
    {
        Map<String, Object> data = new HashMap<>(PROJECT_VIEW_CAPACITY);
        data.put("id", item.getId());
        data.put("name", item.getName());
        data.put("price", item.getPrice());
        data.put("unit", item.getUnit() == null ? "" : item.getUnit());
        data.put("nursingRequirement", item.getNursingRequirement() == null ? "" : item.getNursingRequirement());
        String suffix = detail ? "/image?detail=true" : "/image";
        data.put("image", hasImage(item) ? base + "/" + item.getId() + suffix : "");
        return data;
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<AjaxResult> invalidParameter()
    {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON)
            .body(AjaxResult.error(400, "请使用有效的项目编号和分页参数重新查询。"));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<AjaxResult> unavailable(Exception error, HttpServletResponse response)
    {
        log.error("S 小程序护理项目查询失败，异常类型={}", error.getClass().getSimpleName());
        if (response.getContentType() != null && response.getContentType().startsWith(IMAGE_MEDIA_TYPE_PREFIX))
        {
            return ResponseEntity.internalServerError().build();
        }
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON)
            .body(AjaxResult.error("服务暂时不可用，请稍后重试。若问题持续，请联系管理员。"));
    }
}
