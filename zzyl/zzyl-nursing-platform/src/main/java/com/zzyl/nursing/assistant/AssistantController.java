package com.zzyl.nursing.assistant;

import java.io.IOException;
import java.io.OutputStream;
import java.util.Map;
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
import com.zzyl.common.constant.HttpStatus;
import com.zzyl.common.core.controller.BaseController;
import com.zzyl.common.core.domain.ApiResult;
import com.zzyl.common.core.domain.model.LoginUser;
import com.zzyl.common.enums.BusinessType;
import com.zzyl.common.exception.ServiceException;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;

/**
 * 管理员工与栖巡助手的流式对话、会话列表和消息历史。
 *
 * @author zzyl
 */
@Api(tags = "栖巡助手")
@Validated
@RestController
@RequestMapping("/nursing/assistant")
@PreAuthorize("@ss.hasPermi('nursing:assistant:chat')")
public class AssistantController extends BaseController
{
    private static final String QUERY_FIELD = "query";
    private static final String CONVERSATION_ID_FIELD = "conversationId";
    private static final int MAX_QUERY_LENGTH = 1000;
    private static final int MAX_PAGE_SIZE = 100;
    private static final String INVALID_PAGE_SIZE = "请选择 1 至 " + MAX_PAGE_SIZE + " 条的每页数量。";
    private static final String INVALID_HISTORY_ID = "会话或消息编号无效，请刷新列表后重试。";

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
            if (!isChatRequest(request))
            {
                throw new ServiceException("请检查提问内容和会话编号后重试。", HttpStatus.BAD_REQUEST);
            }
            String query = request.get(QUERY_FIELD).textValue().strip();
            if (query.isEmpty() || query.length() > MAX_QUERY_LENGTH)
            {
                throw new ServiceException("请输入 1 至 " + MAX_QUERY_LENGTH + " 字的问题。", HttpStatus.BAD_REQUEST);
            }
            if (AssistantPrivacy.hasContact(query))
            {
                throw new ServiceException("请移除证件号、联系方式或链接后再提问。", HttpStatus.BAD_REQUEST);
            }
            client.chat(employee(getLoginUser()), query,
                optionalId(request.path(CONVERSATION_ID_FIELD).asText("")), output);
        }
        catch (ServiceException e)
        {
            DifyReply.send(output, Map.of("event", "error", "msg", e.getMessage()));
        }
    }

    /** 只允许问题和可选会话编号，员工身份统一从登录态获取。 */
    private static boolean isChatRequest(JsonNode request)
    {
        if (request == null || !request.isObject() || !request.path(QUERY_FIELD).isTextual())
        {
            return false;
        }
        JsonNode conversationId = request.get(CONVERSATION_ID_FIELD);
        if (conversationId == null)
        {
            return request.size() == 1;
        }
        return request.size() == 2 && (conversationId.isNull() || conversationId.isTextual());
    }

    @ApiOperation("分页查看当前员工的会话")
    @GetMapping("/conversations")
    public ApiResult<Map<String, Object>> conversations(@RequestParam(required = false) String lastId,
                                               @RequestParam(defaultValue = "20") int limit)
    {
        return ApiResult.ok(client.conversations(employee(getLoginUser()), optionalId(lastId), pageSize(limit)));
    }

    @ApiOperation("按时间从旧到新查看会话消息")
    @GetMapping("/messages")
    public ApiResult<Map<String, Object>> messages(@RequestParam String conversationId, @RequestParam(required = false) String firstId,
                                          @RequestParam(defaultValue = "20") int limit)
    {
        return ApiResult.ok(client.messages(employee(getLoginUser()), id(conversationId), optionalId(firstId), pageSize(limit)));
    }

    @ApiOperation("删除当前员工的会话")
    @Log(title = "栖巡助手会话", businessType = BusinessType.DELETE, isSaveRequestData = false, isSaveResponseData = false)
    @DeleteMapping("/conversations/{conversationId}")
    public ApiResult<Void> delete(@PathVariable String conversationId)
    {
        client.delete(employee(getLoginUser()), id(conversationId));
        return ApiResult.ok();
    }

    /** 权限变化时切换会话身份，避免从旧消息读取已无权查看的数据。 */
    static String employee(LoginUser login)
    {
        return "qx-" + login.getUserId() + "-" + AssistantToolGuard.mask(login);
    }

    private static int pageSize(int limit)
    {
        if (limit < 1 || limit > MAX_PAGE_SIZE)
        {
            throw new ServiceException(INVALID_PAGE_SIZE, HttpStatus.BAD_REQUEST);
        }
        return limit;
    }

    private static String optionalId(String value)
    {
        return value == null || value.isEmpty() ? "" : id(value);
    }

    private static String id(String value)
    {
        if (!DifyClient.isValidId(value))
        {
            throw new ServiceException(INVALID_HISTORY_ID, HttpStatus.BAD_REQUEST);
        }
        return value;
    }

    @ExceptionHandler(ServiceException.class)
    public ApiResult<Void> failed(ServiceException error)
    {
        return ApiResult.fail(error.getCode() == null ? HttpStatus.ERROR : error.getCode(), error.getMessage());
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MissingServletRequestParameterException.class,
        MethodArgumentTypeMismatchException.class})
    public ApiResult<Void> invalid()
    {
        return ApiResult.fail(HttpStatus.BAD_REQUEST, "请求格式有误，请检查输入并刷新会话列表后重试。");
    }
}
