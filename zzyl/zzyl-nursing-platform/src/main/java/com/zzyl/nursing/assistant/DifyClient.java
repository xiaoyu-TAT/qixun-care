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
import org.springframework.stereotype.Service;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zzyl.common.exception.ServiceException;
import lombok.extern.slf4j.Slf4j;

/** 对接员工助手和照护摘要，外部响应不直接返回给管理端。 */
@Slf4j
@Service
public class DifyClient
{
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String NOT_CONFIGURED = "助手服务尚未正确配置，请联系管理员检查配置。";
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
        if (!conversationId.isEmpty()) body.put("conversation_id", conversationId);
        try
        {
            request("POST", "/chat-messages", body, input -> {
                DifyReply.stream(input, output);
                return null;
            });
        }
        catch (DifyReply.Disconnected e)
        {
            stop(user, e.taskId);
        }
    }

    /** 独立、一次性的摘要会话不具备员工工具的回调权限。 */
    public String composeBrief(String prompt)
    {
        var body = Map.<String, Object>of("user", "brief-" + UUID.randomUUID(), "inputs", Map.of(),
            "query", prompt, "response_mode", "streaming");
        return request("POST", "/chat-messages", body, DifyReply::brief);
    }

    private void stop(String user, String taskId)
    {
        if (taskId == null || !taskId.matches("(?i)[a-f0-9]{8}-(?:[a-f0-9]{4}-){3}[a-f0-9]{12}")) return;
        try
        {
            request("POST", "/chat-messages/" + taskId + "/stop", Map.of("user", user), input -> null);
        }
        catch (ServiceException e)
        {
            log.warn("S 助手停止生成未成功，状态码={}", e.getCode());
        }
    }

    Map<String, Object> conversations(String user, String lastId, int limit)
    {
        String path = "/conversations?user=" + user + "&limit=" + limit;
        if (!lastId.isEmpty()) path += "&last_id=" + lastId;
        JsonNode page = getPage(path);
        List<Map<String, String>> items = new ArrayList<>();
        for (JsonNode entry : page.path("data"))
        {
            String name = DifyReply.visible(entry.path("name").asText("")).strip();
            items.add(Map.of("id", entry.path("id").asText(), "name", name.isEmpty() ? "新会话" : name));
        }
        return Map.of("items", items, "hasMore", page.path("has_more").asBoolean());
    }

    Map<String, Object> messages(String user, String conversationId, String firstId, int limit)
    {
        String path = messagesPath(user, conversationId, limit);
        if (!firstId.isEmpty()) path += "&first_id=" + firstId;
        JsonNode page = getPage(path);
        List<Map<String, Object>> items = new ArrayList<>();
        // Dify 已将每页消息按时间升序排列，first_id 取最早一条。
        for (JsonNode entry : page.path("data"))
        {
            String answer = "error".equals(entry.path("status").asText())
                ? "本次回复失败，请重新提问。" : DifyReply.visible(entry.path("answer").asText(""));
            if (answer.isBlank()) answer = "未收到完整回复，请重新提问。";
            items.add(Map.of("id", entry.path("id").asText(), "query", entry.path("query").asText(""),
                "answer", answer, "sources", DifyReply.sources(entry)));
        }
        return Map.of("items", items, "hasMore", page.path("has_more").asBoolean());
    }

    void delete(String user, String conversationId)
    {
        // 通过按应用和员工隔离的消息查询确认会话归属，再执行删除。
        getPage(messagesPath(user, conversationId, 1));
        request("DELETE", "/conversations/" + conversationId, Map.of("user", user), input -> null);
    }

    private static String messagesPath(String user, String conversationId, int limit)
    {
        return "/messages?user=" + user + "&conversation_id=" + conversationId + "&limit=" + limit;
    }

    private JsonNode getPage(String path)
    {
        return request("GET", path, null, input -> {
            JsonNode page = JSON.readTree(input);
            if (page == null || !page.path("data").isArray() || !page.path("has_more").isBoolean())
            {
                throw unavailable();
            }
            return page;
        });
    }

    private <T> T request(String method, String path, Map<String, Object> body, ResponseReader<T> reader)
    {
        String base = settings.getBaseUrl().strip();
        String key = settings.getApiKey().strip();
        if (base.isEmpty() || key.isEmpty()) throw new ServiceException(NOT_CONFIGURED, 503);
        if (base.endsWith("/")) base = base.substring(0, base.length() - 1);

        HttpURLConnection connection = null;
        try
        {
            URL url = new URL(base + path);
            if (!"http".equals(url.getProtocol()) && !"https".equals(url.getProtocol()))
            {
                throw new ServiceException(NOT_CONFIGURED, 503);
            }
            connection = (HttpURLConnection) url.openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(5000);
            connection.setReadTimeout("/chat-messages".equals(path) ? 90000 : 15000);
            connection.setRequestMethod(method);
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
            int status = connection.getResponseCode();
            if (status == 401 || status == 403) throw new ServiceException(NOT_CONFIGURED, 503);
            if (status == 404) throw new ServiceException("会话或消息不可用，请刷新列表或新建会话。", 404);
            if (status != 200 && !(status == 204 && "DELETE".equals(method))) throw unavailable();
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
            if (connection != null) connection.disconnect();
        }
    }

    static ServiceException unavailable()
    {
        return new ServiceException("助手服务暂时不可用，请稍后重试。若问题持续，请联系管理员。", 503);
    }

    @FunctionalInterface
    private interface ResponseReader<T>
    {
        T read(InputStream input) throws IOException;
    }
}
