package com.zzyl.nursing.wechat;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zzyl.common.exception.ServiceException;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.function.LongSupplier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * 微信小程序登录与手机号授权。只缓存应用令牌，不保存用户会话密钥或授权码。
 *
 * @author zzyl
 */
@Service
@Slf4j
public class WechatService
{
    private static final Set<Integer> INVALID_TOKEN_ERRORS = Set.of(40001, 40014, 42001);
    private static final int CODE_MAX_LENGTH = 512;
    private static final int CODE_LIFETIME_SECONDS = 300;
    private static final int CLOCK_SKEW_SECONDS = 60;
    private static final String APP_ID = "appid";
    private static final String ERROR_CODE = "errcode";
    private static final String OPEN_ID_PATTERN = "[a-zA-Z0-9_-]{1,64}";
    private static final String PHONE_PATTERN = "[0-9]{7,20}";
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    private final ObjectMapper json = new ObjectMapper()
        .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
        .enable(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY);
    private final String appId;
    private final String secret;
    private final String baseUrl;
    private final LongSupplier epochSeconds;
    private String accessToken;
    private long refreshAt;

    @Autowired
    public WechatService(@Value("${ZZYL_WECHAT_APP_ID:}") String appId,
                         @Value("${ZZYL_WECHAT_APP_SECRET:}") String secret)
    {
        this(appId, secret, "https://api.weixin.qq.com", () -> Instant.now().getEpochSecond());
    }

    WechatService(String appId, String secret, String baseUrl, LongSupplier epochSeconds)
    {
        this.appId = appId.trim();
        this.secret = secret.trim();
        this.baseUrl = baseUrl;
        this.epochSeconds = epochSeconds;
    }

    public String getOpenId(String code)
    {
        checkCode(code);
        JsonNode result = request("/sns/jscode2session?appid=" + encode(appId) + "&secret=" + encode(secret)
            + "&js_code=" + encode(code) + "&grant_type=authorization_code", null);
        String openId = result.path("openid").textValue();
        int error = errorCode(result);
        if (error != 0 || openId == null || !openId.matches(OPEN_ID_PATTERN))
        {
            // 微信请求和完整响应可能包含密钥、临时码等信息，仅记录错误编号。
            log.warn("微信登录校验失败，错误编号={}", error);
            switch (error)
            {
                case 40013:
                case 40125:
                    throw new ServiceException("微信登录配置有误，请联系管理员检查小程序配置。");
                case 40029:
                case 40163:
                    throw new ServiceException("微信登录凭证校验失败，请重新登录");
                case 45011:
                    throw new ServiceException("微信登录请求频繁，请稍后再试。");
                case 40226:
                    throw new ServiceException("微信暂时限制了本次登录，请核对微信账号状态后重试。");
                default:
                    throw new ServiceException("微信登录服务暂时不可用，请稍后重试。若问题持续，请联系管理员。");
            }
        }
        return openId;
    }

    public String getPhone(String phoneCode)
    {
        return getPhone(phoneCode, null);
    }

    /** 绑定时传入当前会员的 OpenID，由微信校验手机号授权码与登录用户的绑定关系。 */
    public String getPhone(String phoneCode, String openId)
    {
        checkCode(phoneCode);
        Map<String, String> body = openId == null ? Map.of("code", phoneCode)
            : Map.of("code", phoneCode, "openid", openId);
        String token = token();
        JsonNode result = request("/wxa/business/getuserphonenumber?access_token=" + encode(token), body);
        int error = errorCode(result);
        if (INVALID_TOKEN_ERRORS.contains(error))
        {
            // 清除提前失效的令牌，不自动重放一次性手机号授权码。
            invalidate(token);
        }
        JsonNode info = result.path("phone_info");
        JsonNode mark = info.path("watermark");
        JsonNode timestamp = mark.path("timestamp");
        long now = epochSeconds.getAsLong();
        String phone = info.path("phoneNumber").textValue();
        // 授权码有效期五分钟，允许一分钟时钟偏差。
        if (!result.has(ERROR_CODE) || error != 0 || !appId.equals(mark.path(APP_ID).textValue())
            || !timestamp.isIntegralNumber() || !timestamp.canConvertToLong()
            || timestamp.longValue() < now - CODE_LIFETIME_SECONDS - CLOCK_SKEW_SECONDS
            || timestamp.longValue() > now + CLOCK_SKEW_SECONDS
            || phone == null || !phone.matches(PHONE_PATTERN))
        {
            throw new ServiceException("微信手机号校验失败，请重新授权");
        }
        return phone;
    }

    private void checkCode(String code)
    {
        if (appId.isBlank() || secret.isBlank())
        {
            throw new ServiceException("尚未配置微信小程序登录，请联系管理员");
        }
        if (code == null || code.isBlank() || code.length() > CODE_MAX_LENGTH)
        {
            throw new ServiceException("微信授权码无效，请重新授权");
        }
    }

    private synchronized String token()
    {
        long now = epochSeconds.getAsLong();
        if (accessToken != null && now < refreshAt)
        {
            return accessToken;
        }
        JsonNode result = request("/cgi-bin/stable_token", Map.of(
            "grant_type", "client_credential", APP_ID, appId, "secret", secret));
        String value = result.path("access_token").textValue();
        JsonNode expires = result.path("expires_in");
        if (errorCode(result) != 0 || value == null || value.isBlank()
            || !expires.isIntegralNumber() || !expires.canConvertToInt() || expires.intValue() <= 0)
        {
            throw new ServiceException("微信小程序获取接口凭据失败，请稍后重试");
        }
        accessToken = value;
        int ttl = Math.min(expires.intValue(), 7200);
        refreshAt = now + ttl - Math.min(60, ttl / 2);
        return accessToken;
    }

    private synchronized void invalidate(String token)
    {
        if (token.equals(accessToken))
        {
            accessToken = null;
        }
    }

    private int errorCode(JsonNode result)
    {
        JsonNode code = result.get(ERROR_CODE);
        if (code == null)
        {
            return 0;
        }
        return code.isIntegralNumber() && code.canConvertToInt() ? code.intValue() : -1;
    }

    private String encode(String value)
    {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private JsonNode request(String path, Map<String, String> body)
    {
        try
        {
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(5));
            if (body != null)
            {
                builder.header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(body)));
            }
            HttpResponse<byte[]> response = http.send(builder.build(), HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() != java.net.HttpURLConnection.HTTP_OK)
            {
                throw new ServiceException("微信服务暂不可用，请稍后重试");
            }
            return json.readTree(response.body());
        }
        catch (InterruptedException e)
        {
            Thread.currentThread().interrupt();
            throw new ServiceException("微信授权已中断，请重试");
        }
        catch (HttpTimeoutException e)
        {
            throw new ServiceException("微信服务响应超时，请稍后重试");
        }
        catch (IOException | IllegalArgumentException e)
        {
            // 请求地址和响应可能含密钥或用户信息，不传递原始异常。
            throw new ServiceException("微信服务请求失败，请稍后重试");
        }
    }
}
