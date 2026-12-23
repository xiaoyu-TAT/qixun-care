package com.zzyl.nursing.wechat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import com.zzyl.common.exception.ServiceException;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.mock.env.MockEnvironment;

class WechatServiceTest
{
    private final ObjectMapper json = new ObjectMapper();
    private final AtomicLong now = new AtomicLong(1700000000L);
    private final Queue<String> requests = new ConcurrentLinkedQueue<>();
    private final Queue<JsonNode> bodies = new ConcurrentLinkedQueue<>();
    private HttpServer server;
    private WechatService client;
    private volatile int status = 200;
    private volatile String session = "{\"openid\":\"test-user\",\"session_key\":\"unused\"}";
    private volatile String token = "{\"access_token\":\"test+/=\",\"expires_in\":7200}";
    private volatile String phone;

    @BeforeEach
    void setUp() throws IOException
    {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            requests.add(exchange.getRequestMethod() + " " + exchange.getRequestURI());
            if ("POST".equals(exchange.getRequestMethod()))
            {
                bodies.add(json.readTree(exchange.getRequestBody()));
            }
            String result;
            switch (path)
            {
                case "/sns/jscode2session":
                    result = session;
                    break;
                case "/cgi-bin/stable_token":
                    result = token;
                    break;
                case "/wxa/business/getuserphonenumber":
                    result = phone == null ? phoneResult("demo", now.get(), "00000000000") : phone;
                    break;
                default:
                    result = "{}";
            }
            byte[] bytes = result.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        client = new WechatService("demo", "test&key", "http://127.0.0.1:" + server.getAddress().getPort(), now::get);
    }

    @AfterEach
    void stop()
    {
        server.stop(0);
    }

    private String phoneResult(String appId, long timestamp, String phoneNumber)
    {
        return "{\"errcode\":0,\"phone_info\":{\"phoneNumber\":\"" + phoneNumber
            + "\",\"watermark\":{\"appid\":\"" + appId + "\",\"timestamp\":" + timestamp + "}}}";
    }

    @Test
    void loginUsesSeparateCodesAndBindsPhoneToOpenId() throws IOException
    {
        String id = client.getOpenId("a+b/c=&");
        assertEquals("test-user", id);
        assertEquals("00000000000", client.getPhone("phone-code", id));
        assertEquals("GET /sns/jscode2session?appid=demo&secret=test%26key&js_code=a%2Bb%2Fc%3D%26"
            + "&grant_type=authorization_code", requests.remove());
        assertEquals("POST /cgi-bin/stable_token", requests.remove());
        assertEquals(json.readTree("{\"grant_type\":\"client_credential\",\"appid\":\"demo\",\"secret\":\"test&key\"}"),
            bodies.remove());
        assertEquals("POST /wxa/business/getuserphonenumber?access_token=test%2B%2F%3D", requests.remove());
        assertEquals(json.readTree("{\"code\":\"phone-code\",\"openid\":\"test-user\"}"), bodies.remove());
    }

    @Test
    void tokenIsCachedUntilShortlyBeforeExpiry()
    {
        client.getPhone("first");
        bodies.remove();
        assertFalse(bodies.remove().has("openid"));
        now.addAndGet(7139);
        client.getPhone("second");
        assertEquals(3, requests.size());
        token = "{\"access_token\":\"next\",\"expires_in\":7200}";
        now.incrementAndGet();
        client.getPhone("third");
        assertEquals(5, requests.size());
        assertTrue(requests.contains("POST /wxa/business/getuserphonenumber?access_token=next"));
    }

    @Test
    void rejectedTokenIsDiscardedWithoutReplayingPhoneCode()
    {
        phone = "{\"errcode\":42001,\"errmsg\":\"private\"}";
        ServiceException error = assertThrows(ServiceException.class, () -> client.getPhone("first"));
        assertFalse(error.getMessage().contains("private"));
        assertEquals(2, requests.size());
        phone = null;
        assertEquals("00000000000", client.getPhone("second"));
        assertEquals(4, requests.size());
    }

    @Test
    void rejectsUnconfiguredAndInvalidCallsBeforeSendingRequests()
    {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext())
        {
            context.setEnvironment(new MockEnvironment());
            context.register(WechatService.class);
            context.refresh();
            WechatService blank = context.getBean(WechatService.class);
            assertThrows(ServiceException.class, () -> blank.getOpenId("code"));
            assertThrows(ServiceException.class, () -> blank.getPhone("phone-code"));
        }
        assertThrows(ServiceException.class, () -> client.getOpenId(null));
        assertThrows(ServiceException.class, () -> client.getPhone(" "));
        assertTrue(requests.isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = { "{\"errcode\":40029,\"errmsg\":\"private\",\"openid\":\"test\"}",
        "{\"openid\":\" \"}", "{\"openid\":123}", "{\"openid\":\"test\"}private", "private", "" })
    void rejectsInvalidLoginResponsesWithoutLeakingDetails(String response)
    {
        session = response;
        ServiceException error = assertThrows(ServiceException.class, () -> client.getOpenId("private"));
        assertFalse(error.getMessage().contains("private"));
        assertNull(error.getCause());
        assertNull(error.getDetailMessage());
    }

    @Test
    void loginDistinguishesConfigurationProblemsFromExpiredCodes()
    {
        session = "{\"errcode\":40125,\"errmsg\":\"private\"}";
        ServiceException config = assertThrows(ServiceException.class, () -> client.getOpenId("test"));
        assertEquals("微信登录配置有误，请联系管理员检查小程序配置。", config.getMessage());
        session = "{\"errcode\":40029,\"errmsg\":\"private\"}";
        ServiceException expired = assertThrows(ServiceException.class, () -> client.getOpenId("test"));
        assertEquals("微信登录凭证校验失败，请重新登录", expired.getMessage());
        session = "{\"errcode\":45011,\"errmsg\":\"private\"}";
        ServiceException busy = assertThrows(ServiceException.class, () -> client.getOpenId("test"));
        assertEquals("微信登录请求频繁，请稍后再试。", busy.getMessage());
    }

    @Test
    void rejectsHttpErrorsWithoutLeakingDetails()
    {
        status = 503;
        session = "private";
        ServiceException error = assertThrows(ServiceException.class, () -> client.getOpenId("private"));
        assertFalse(error.getMessage().contains("private"));
        assertNull(error.getCause());
    }

    @Test
    void rejectsWrongApplicationExpiredFutureOrMissingWatermarkAndInvalidPhone()
    {
        phone = phoneResult("other", now.get(), "00000000000");
        assertThrows(ServiceException.class, () -> client.getPhone("first"));
        phone = phoneResult("demo", now.get() - 361, "00000000000");
        assertThrows(ServiceException.class, () -> client.getPhone("second"));
        phone = phoneResult("demo", now.get() + 61, "00000000000");
        assertThrows(ServiceException.class, () -> client.getPhone("third"));
        phone = "{\"errcode\":0,\"phone_info\":{\"phoneNumber\":\"00000000000\"}}";
        assertThrows(ServiceException.class, () -> client.getPhone("fourth"));
        phone = phoneResult("demo", now.get(), "not-a-number");
        assertThrows(ServiceException.class, () -> client.getPhone("fifth"));
    }

    @Test
    void unusableTokenIsNotCachedOrForwarded()
    {
        token = "{\"access_token\":\"bad\",\"expires_in\":0}";
        assertThrows(ServiceException.class, () -> client.getPhone("first"));
        assertEquals(1, requests.size());
        token = "{\"access_token\":\"new\",\"expires_in\":7200}";
        assertEquals("00000000000", client.getPhone("second"));
        assertEquals(3, requests.size());
    }
}
