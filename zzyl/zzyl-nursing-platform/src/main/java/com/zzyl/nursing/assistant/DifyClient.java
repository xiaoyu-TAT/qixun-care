package com.zzyl.nursing.assistant;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zzyl.common.exception.ServiceException;
import lombok.extern.slf4j.Slf4j;

/**
 * 对接员工助手和照护摘要，外部响应不直接返回给管理端。
 *
 * @author zzyl
 */
@Slf4j
@Service
public class DifyClient
{
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Pattern DIFY_ID = Pattern.compile("(?i)[a-f0-9]{8}-(?:[a-f0-9]{4}-){3}[a-f0-9]{12}");
    private static final String CHAT_PATH = "/chat-messages";
    private static final String CONVERSATION_ID_FIELD = "conversation_id";
    private static final String PAGE_DATA_FIELD = "data";
    private static final String HAS_MORE_FIELD = "has_more";
    private static final String CONVERSATION_CURSOR = "&last_id=";
    private static final String MESSAGE_CURSOR = "&first_id=";
    private static final String PATH_SEPARATOR = "/";
    private static final String HTTP_SCHEME = "http";
    private static final String HTTPS_SCHEME = "https";
    private static final String NOT_CONFIGURED = "助手服务尚未正确配置，请联系管理员检查配置。";
    private static final String HISTORY_NOT_FOUND = "会话或消息不可用，请刷新列表或新建会话。";

    private final DifyProperties settings;

    public DifyClient(DifyProperties settings)
    {
        this.settings = settings;
    }

    void chat(String user, String query, String conversationId, OutputStream output)
    {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("user", user);
        body.put("query", query);
        body.put("inputs", Map.of());
        body.put("response_mode", "streaming");
        if (!conversationId.isEmpty())
        {
            body.put(CONVERSATION_ID_FIELD, conversationId);
        }
        try
        {
            request(HttpMethod.POST, CHAT_PATH, body, input -> {
                DifyReply.stream(input, output);
                return null;
            });
        }
        catch (DifyReply.DisconnectedException e)
        {
            stop(user, e.taskId);
        }
    }

    /** 独立、一次性的摘要会话不具备员工工具的回调权限。 */
    public String composeBrief(String prompt)
    {
        var body = Map.<String, Object>of("user", "brief-" + UUID.randomUUID(), "inputs", Map.of(),
            "query", prompt, "response_mode", "streaming");
        return request(HttpMethod.POST, CHAT_PATH, body, DifyReply::brief);
    }

    /** 会话、消息和停止生成所用的任务编号遵循相同的 Dify 编号格式。 */
    static boolean isValidId(String value)
    {
        return value != null && DIFY_ID.matcher(value).matches();
    }

    private void stop(String user, String taskId)
    {
        if (!isValidId(taskId))
        {
            return;
        }
        try
        {
            request(HttpMethod.POST, CHAT_PATH + PATH_SEPARATOR + taskId + "/stop", Map.of("user", user), input -> null);
        }
        catch (ServiceException e)
        {
            log.warn("S 助手停止生成未成功，状态码={}", e.getCode());
        }
    }

    Map<String, Object> conversations(String user, String lastId, int limit)
    {
        String path = "/conversations?user=" + user + "&limit=" + limit;
        if (!lastId.isEmpty())
        {
            path += CONVERSATION_CURSOR + lastId;
        }
        JsonNode page = getPage(path);
        List<Map<String, String>> items = new ArrayList<>();
        for (JsonNode entry : page.path(PAGE_DATA_FIELD))
        {
            String name = DifyReply.visible(entry.path("name").asText("")).strip();
            items.add(Map.of("id", entry.path("id").asText(), "name", name.isEmpty() ? "新会话" : name));
        }
        return Map.of("items", items, "hasMore", page.path(HAS_MORE_FIELD).asBoolean());
    }

    Map<String, Object> messages(String user, String conversationId, String firstId, int limit)
    {
        String path = messagesPath(user, conversationId, limit);
        if (!firstId.isEmpty())
        {
            path += MESSAGE_CURSOR + firstId;
        }
        JsonNode page = getPage(path);
        List<Map<String, Object>> items = new ArrayList<>();
        // Dify 已将每页消息按时间升序排列，first_id 取最早一条。
        for (JsonNode entry : page.path(PAGE_DATA_FIELD))
        {
            String answer = "error".equals(entry.path("status").asText())
                ? "本次回复失败，请重新提问。" : DifyReply.visible(entry.path("answer").asText(""));
            if (answer.isBlank())
            {
                answer = "未收到完整回复，请重新提问。";
            }
            items.add(Map.of("id", entry.path("id").asText(), "query", entry.path("query").asText(""),
                "answer", answer, "sources", DifyReply.sources(entry)));
        }
        return Map.of("items", items, "hasMore", page.path(HAS_MORE_FIELD).asBoolean());
    }

    void delete(String user, String conversationId)
    {
        // 通过按应用和员工隔离的消息查询确认会话归属，再执行删除。
        getPage(messagesPath(user, conversationId, 1));
        request(HttpMethod.DELETE, "/conversations/" + conversationId, Map.of("user", user), input -> null);
    }

    private static String messagesPath(String user, String conversationId, int limit)
    {
        return "/messages?user=" + user + "&conversation_id=" + conversationId + "&limit=" + limit;
    }

    private JsonNode getPage(String path)
    {
        return request(HttpMethod.GET, path, null, input -> {
            JsonNode page = JSON.readTree(input);
            if (page == null || !page.path(PAGE_DATA_FIELD).isArray() || !page.path(HAS_MORE_FIELD).isBoolean())
            {
                throw unavailable();
            }
            return page;
        });
    }

    private <T> T request(HttpMethod method, String path, Map<String, Object> body, ResponseReader<T> reader)
    {
        String base = settings.getBaseUrl().strip();
        String key = settings.getApiKey().strip();
        if (base.isEmpty() || key.isEmpty())
        {
            throw new ServiceException(NOT_CONFIGURED, HttpURLConnection.HTTP_UNAVAILABLE);
        }
        if (base.endsWith(PATH_SEPARATOR))
        {
            base = base.substring(0, base.length() - PATH_SEPARATOR.length());
        }

        HttpURLConnection connection = null;
        try
        {
            URL url = new URL(base + path);
            if (!HTTP_SCHEME.equals(url.getProtocol()) && !HTTPS_SCHEME.equals(url.getProtocol()))
            {
                throw new ServiceException(NOT_CONFIGURED, HttpURLConnection.HTTP_UNAVAILABLE);
            }
            connection = (HttpURLConnection) url.openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(CHAT_PATH.equals(path) ? 90000 : 15000);
            connection.setRequestMethod(method.name());
            connection.setRequestProperty("Authorization", "Bearer " + key);
            if (body != null)
            {
                byte[] bytes = JSON.writeValueAsBytes(body);
                connection.setRequestProperty("Content-Type", "application/json");
                connection.setFixedLengthStreamingMode(bytes.length);
                connection.setDoOutput(true);
                try (OutputStream out = connection.getOutputStream())
                {
                    out.write(bytes);
                }
            }
            checkResponse(method, connection.getResponseCode());
            try (InputStream input = connection.getInputStream())
            {
                return reader.read(input);
            }
        }
        catch (IOException | IllegalArgumentException e)
        {
            log.warn("S 助手请求失败，方法={}，异常类型={}", method, e.getClass().getSimpleName());
            throw unavailable();
        }
        finally
        {
            if (connection != null)
            {
                connection.disconnect();
            }
        }
    }

    private static void checkResponse(HttpMethod method, int status)
    {
        if (status == HttpURLConnection.HTTP_UNAUTHORIZED || status == HttpURLConnection.HTTP_FORBIDDEN)
        {
            throw new ServiceException(NOT_CONFIGURED, HttpURLConnection.HTTP_UNAVAILABLE);
        }
        if (status == HttpURLConnection.HTTP_NOT_FOUND)
        {
            throw new ServiceException(HISTORY_NOT_FOUND, HttpURLConnection.HTTP_NOT_FOUND);
        }
        boolean deleted = method == HttpMethod.DELETE && status == HttpURLConnection.HTTP_NO_CONTENT;
        if (status != HttpURLConnection.HTTP_OK && !deleted)
        {
            throw unavailable();
        }
    }

    static ServiceException unavailable()
    {
        return new ServiceException("助手服务暂时不可用，请稍后重试。若问题持续，请联系管理员。",
            HttpURLConnection.HTTP_UNAVAILABLE);
    }

    @FunctionalInterface
    private interface ResponseReader<T>
    {
        /**
         * 在连接关闭前处理助手返回的响应体。
         *
         * @param input 已通过状态码检查的响应流
         * @return 解析后的业务结果，无需保留结果时返回 {@code null}
         * @throws IOException 读取响应或解析内容失败
         */
        T read(InputStream input) throws IOException;
    }
}
