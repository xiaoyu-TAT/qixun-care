package com.zzyl.nursing.assistant;

import java.io.IOException;
import java.io.OutputStream;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import javax.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import com.fasterxml.jackson.databind.JsonNode;
import com.zzyl.common.annotation.Log;
import com.zzyl.common.constant.Constants;
import com.zzyl.common.core.controller.BaseController;
import com.zzyl.common.core.domain.R;
import com.zzyl.common.core.domain.model.LoginUser;
import com.zzyl.common.enums.BusinessType;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.common.utils.SecurityUtils;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;

@Api(tags = "栖巡助手")
@Validated
@RestController
@RequestMapping("/nursing/assistant")
@PreAuthorize("@ss.hasPermi('nursing:assistant:chat')")
public class AssistantController extends BaseController
{
    private static final Pattern ID = Pattern.compile("(?i)[a-f0-9]{8}-(?:[a-f0-9]{4}-){3}[a-f0-9]{12}");
    private final DifyClient client;

    public AssistantController(DifyClient client)
    {
        this.client = client;
    }

    @ApiOperation("向栖巡助手提问并接收流式答复")
    @PostMapping(value = "/chat", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public void chat(@RequestBody(required = false) JsonNode request, HttpServletResponse response) throws IOException
    {
        response.setContentType("text/event-stream;charset=UTF-8");
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("X-Accel-Buffering", "no");
        OutputStream output = response.getOutputStream();
        try
        {
            if (request == null || !request.isObject() || !request.path("query").isTextual()
                    || request.size() != (request.has("conversationId") ? 2 : 1)
                    || (request.hasNonNull("conversationId") && !request.get("conversationId").isTextual()))
            {
                throw new ServiceException("请检查提问内容和会话编号后重试。", 400);
            }
            String query = request.get("query").textValue().strip();
            if (query.isEmpty() || query.length() > 1000)
            {
                throw new ServiceException("请输入 1 至 1000 字的问题。", 400);
            }
            if (AssistantPrivacy.hasContact(query))
                throw new ServiceException("请移除证件号、联系方式或链接后再提问。", 400);
            client.chat(employee(getLoginUser()), query, optionalId(request.path("conversationId").asText("")), output);
        }
        catch (ServiceException e)
        {
            DifyReply.send(output, Map.of("event", "error", "msg", e.getMessage()));
        }
    }

    @ApiOperation("分页查看当前员工的会话")
    @GetMapping("/conversations")
    public R<Map<String, Object>> conversations(@RequestParam(required = false) String lastId,
                                               @RequestParam(defaultValue = "20") int limit)
    {
        return R.ok(client.conversations(employee(getLoginUser()), optionalId(lastId), pageSize(limit)));
    }

    @ApiOperation("按时间从旧到新查看会话消息")
    @GetMapping("/messages")
    public R<Map<String, Object>> messages(@RequestParam String conversationId, @RequestParam(required = false) String firstId,
                                          @RequestParam(defaultValue = "20") int limit)
    {
        return R.ok(client.messages(employee(getLoginUser()), id(conversationId), optionalId(firstId), pageSize(limit)));
    }

    @ApiOperation("删除当前员工的会话")
    @Log(title = "栖巡助手会话", businessType = BusinessType.DELETE, isSaveRequestData = false, isSaveResponseData = false)
    @DeleteMapping("/conversations/{conversationId}")
    public R<Void> delete(@PathVariable String conversationId)
    {
        client.delete(employee(getLoginUser()), id(conversationId));
        return R.ok();
    }

    // 权限变化时切换会话身份，避免从旧消息读取已无权查看的数据。
    static String employee(LoginUser login)
    {
        Long userId = login.getUserId();
        Set<String> permissions = login.getPermissions();
        int mask = 0;
        if (SecurityUtils.isAdmin(userId) || permissions.contains(Constants.ALL_PERMISSION))
        {
            mask = 7;
        }
        else
        {
            if (permissions.contains("nursing:assistant:reservation")) mask |= 1;
            if (permissions.contains("nursing:assistant:basic")) mask |= 2;
            if (permissions.contains("nursing:assistant:health")) mask |= 4;
        }
        return "qx-" + userId + "-" + mask;
    }

    private static int pageSize(int limit)
    {
        if (limit < 1 || limit > 100) throw new ServiceException("请选择 1 至 100 条的每页数量。", 400);
        return limit;
    }

    private static String optionalId(String value)
    {
        return value == null || value.isEmpty() ? "" : id(value);
    }

    private static String id(String value)
    {
        if (!ID.matcher(value).matches()) throw new ServiceException("会话或消息编号无效，请刷新列表后重试。", 400);
        return value;
    }

    @ExceptionHandler(ServiceException.class)
    public R<Void> failed(ServiceException error)
    {
        return R.fail(error.getCode() == null ? 500 : error.getCode(), error.getMessage());
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MissingServletRequestParameterException.class,
        MethodArgumentTypeMismatchException.class})
    public R<Void> invalid()
    {
        return R.fail(400, "请求格式有误，请检查输入并刷新会话列表后重试。");
    }
}
