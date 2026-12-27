package com.zzyl.nursing.health;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zzyl.common.constant.HttpStatus;
import com.zzyl.common.exception.ServiceException;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * 百度千帆 V2 文本生成。错误信息中不能包含请求、模型原文或认证信息。
 *
 * @author zzyl
 */
@Component
public class QianfanClient
{
    private static final String FINISH_REASON_FIELD = "finish_reason";
    private static final String NORMAL_COMPLETION = "stop";

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final ObjectMapper json = new ObjectMapper()
        .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
        .enable(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
        .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
    private final String apiKey;
    private final String baseUrl;
    private final String model;
    private final String prompt;

    public QianfanClient(
        @Value("${baidu.qianfan.api-key:${ZZYL_QIANFAN_API_KEY:}}") String apiKey,
        @Value("${baidu.qianfan.base-url:${ZZYL_QIANFAN_BASE_URL:https://qianfan.baidubce.com/v2/}}") String baseUrl,
        @Value("${baidu.qianfan.model:${ZZYL_QIANFAN_MODEL:ernie-5.5-flash-preview}}") String model) throws IOException
    {
        this.apiKey = apiKey.trim();
        this.baseUrl = baseUrl.trim();
        this.model = model.trim();
        try (InputStream input = new ClassPathResource("health/assessment.txt").getInputStream())
        {
            this.prompt = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    public HealthReport analyze(String reportText)
    {
        if (apiKey.isBlank() || model.isBlank())
        {
            throw new ServiceException("尚未配置百度千帆 API Key 或模型，请联系管理员");
        }
        if (reportText == null || reportText.isBlank())
        {
            throw new ServiceException("体检报告无可读取的文本，请重新上传");
        }
        try
        {
            Map<String, Object> payload = Map.of(
                "model", model, "stream", false, "response_format", Map.of("type", "json_object"),
                "messages", List.of(Map.of("role", "system", "content", prompt),
                    Map.of("role", "user", "content", reportText)));
            HttpRequest request = HttpRequest.newBuilder(endpoint())
                .timeout(Duration.ofSeconds(90))
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(payload))).build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() == HttpStatus.UNAUTHORIZED || response.statusCode() == HttpStatus.FORBIDDEN)
            {
                throw new ServiceException("千帆鉴权失败，请检查 API Key 和模型权限");
            }
            if (response.statusCode() != HttpStatus.SUCCESS)
            {
                throw new ServiceException("千帆请求失败，请检查模型配置或稍后重试");
            }
            JsonNode choice = json.readTree(response.body()).path("choices").path(0);
            String content = choice.path("message").path("content").textValue();
            String finishReason = choice.path(FINISH_REASON_FIELD).asText(NORMAL_COMPLETION);
            if (content == null || content.isBlank() || !NORMAL_COMPLETION.equals(finishReason))
            {
                throw new ServiceException("千帆未返回完整评估结果，请重试");
            }
            return new HealthReport(json.readTree(content));
        }
        catch (InterruptedException e)
        {
            Thread.currentThread().interrupt();
            throw new ServiceException("智能评估已中断，请重试");
        }
        catch (HttpTimeoutException e)
        {
            throw new ServiceException("千帆响应超时，请稍后重试");
        }
        catch (JsonProcessingException e)
        {
            throw new ServiceException("千帆返回的评估数据格式错误，请重试");
        }
        catch (IOException e)
        {
            throw new ServiceException("无法连接千帆服务，请稍后重试");
        }
        catch (IllegalArgumentException e)
        {
            throw new ServiceException("千帆配置不正确，请联系管理员");
        }
    }

    private URI endpoint()
    {
        URI uri = URI.create(baseUrl + (baseUrl.endsWith("/") ? "" : "/") + "chat/completions");
        boolean localTest = "http".equals(uri.getScheme()) && "127.0.0.1".equals(uri.getHost());
        boolean allowedScheme = localTest || "https".equals(uri.getScheme());
        boolean hasExtraComponents = uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null;
        if (uri.getHost() == null || hasExtraComponents || !allowedScheme)
        {
            throw new ServiceException("请检查千帆服务地址，远程调用必须使用 HTTPS");
        }
        return uri;
    }
}
