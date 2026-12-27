package com.zzyl.nursing.assistant;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import com.zzyl.common.core.domain.model.LoginUser;

class AssistantControllerTest
{
    private static final String ROOT = "/nursing/assistant";
    private static final String SESSION = "11111111-1111-4111-9111-111111111111";
    private static final String FIRST = "22222222-2222-4222-8222-222222222222";
    private static final String LAST = "33333333-3333-4333-8333-333333333333";
    private static final String TASK = "44444444-4444-4444-8444-444444444444";
    private static final String RESOURCES = "[{\"document_name\":\"照护手册\",\"content\":\"内部原文\"},"
        + "{\"document_name\":\"照护手册\"}]";
    private final ObjectMapper json = new ObjectMapper();
    private final List<String> calls = new CopyOnWriteArrayList<>();
    private final DifyProperties settings = new DifyProperties();
    private final LoginUser staff = new LoginUser();
    private HttpServer server;
    private MockMvc mvc;
    private volatile JsonNode body;
    private volatile String reply = "";
    private volatile int status = 200;
    private volatile int stopStatus = 200;

    @BeforeEach
    void start() throws IOException
    {
        staff.setUserId(27L);
        staff.setPermissions(Set.of("nursing:assistant:chat"));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(staff, null, List.of()));
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/", exchange -> {
            String method = exchange.getRequestMethod();
            calls.add(method + " " + exchange.getRequestURI());
            if (!method.equals("GET"))
            {
                body = json.readTree(exchange.getRequestBody());
            }
            int code = "Bearer test".equals(exchange.getRequestHeaders().getFirst("Authorization")) ? status : 401;
            if (code == 200 && exchange.getRequestURI().getPath().endsWith("/stop")) code = stopStatus;
            if (code == 302) exchange.getResponseHeaders().set("Location", "/v1/redirect");
            if (method.equals("DELETE") && code == 200) code = 204;
            byte[] data = reply.getBytes(UTF_8);
            exchange.sendResponseHeaders(code, code == 204 ? -1 : data.length);
            if (code != 204) exchange.getResponseBody().write(data);
            exchange.close();
        });
        server.start();
        settings.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/v1/");
        settings.setApiKey("test");
        mvc = MockMvcBuilders.standaloneSetup(new AssistantController(new DifyClient(settings))).build();
    }

    @AfterEach
    void stop()
    {
        SecurityContextHolder.clearContext();
        server.stop(0);
    }

    @Test
    void employeeIdentityChangesWithPermissions()
    {
        assertEquals("qx-27-0", AssistantController.employee(staff));
        staff.setPermissions(Set.of("nursing:assistant:reservation", "nursing:assistant:health"));
        assertEquals("qx-27-5", AssistantController.employee(staff));
        staff.setPermissions(Set.of("nursing:assistant:basic"));
        assertEquals("qx-27-2", AssistantController.employee(staff));
        staff.setPermissions(Set.of("nursing:assistant:tasks", "nursing:care:list", "nursing:care:execute",
            "nursing:assistant:alerts", "nursing:alertData:list", "nursing:assistant:contracts", "nursing:checkIn:query"));
        assertEquals("qx-27-56", AssistantController.employee(staff));
        staff.setPermissions(Set.of("nursing:assistant:tasks", "nursing:care:list", "nursing:care:manage"));
        assertEquals("qx-27-72", AssistantController.employee(staff));
        staff.setPermissions(Set.of("nursing:assistant:alerts"));
        assertEquals("qx-27-0", AssistantController.employee(staff));
        staff.setUserId(1L);
        assertEquals("qx-1-127", AssistantController.employee(staff));
    }

    @Test
    void exposesOnlyAnswerDeltasAndDocumentNames() throws Exception
    {
        reply = ": keep-alive\n\nevent: ping\n\n"
            + "data: {\"event\":\"agent_thought\",\"task_id\":\"" + TASK
            + "\",\"tool_input\":\"内部工具\",\"answer\":\"内部思路\"}\n\n"
            + "data: {\"event\":\"agent_message\",\"answer\":\"答<th\",\"conversation_id\":\"" + SESSION
            + "\",\"message_id\":\"" + FIRST + "\"}\n\n"
            + "data: {\"event\":\"agent_message\",\"answer\":\"ink>内部推理</thi\"}\n\n"
            + "data: {\"event\":\"message\",\"answer\":\"nk>复\\n第二行\"}\n\n"
            + "data: {\"event\":\"message_end\",\"conversation_id\":\"" + SESSION + "\",\"message_id\":\"" + FIRST
            + "\",\"metadata\":{\"retriever_resources\":" + RESOURCES + "}}\n\n";
        String sse = chat("{\"query\":\"如何查资料？\",\"conversationId\":\"" + SESSION + "\"}");
        assertEquals(List.of("POST /v1/chat-messages"), calls);
        assertEquals("qx-27-0", body.path("user").asText());
        assertEquals("streaming", body.path("response_mode").asText());
        assertTrue(body.path("inputs").isObject());
        assertEquals(SESSION, body.path("conversation_id").asText());
        assertFalse(sse.contains("内部"));
        assertFalse(sse.contains(TASK));
        String[] events = sse.split("\n\n");
        assertEquals(3, events.length);
        assertEquals("答", event(events[0]).path("answer").asText());
        assertEquals(SESSION, event(events[0]).path("conversationId").asText());
        assertEquals(FIRST, event(events[0]).path("messageId").asText());
        assertEquals("复\n第二行", event(events[1]).path("answer").asText());
        JsonNode end = event(events[2]);
        assertEquals("end", end.path("event").asText());
        assertEquals(SESSION, end.path("conversationId").asText());
        assertEquals(FIRST, end.path("messageId").asText());
        assertEquals("[\"照护手册\"]", end.path("sources").toString());
    }

    @Test
    void stopsOnlyTheCurrentStreamWhenTheBrowserDisconnects() throws IOException
    {
        reply = "data: {\"event\":\"agent_thought\",\"task_id\":\"" + TASK + "\"}\n\n"
            + "data: {\"event\":\"agent_message\",\"answer\":\"答复\"}\n\n";
        OutputStream disconnected = OutputStream.nullOutputStream();
        disconnected.close();
        for (int result : List.of(200, 404))
        {
            calls.clear();
            stopStatus = result;
            new DifyClient(settings).chat("qx-27-2", "问题", "", disconnected);
            assertEquals(List.of("POST /v1/chat-messages", "POST /v1/chat-messages/" + TASK + "/stop"), calls);
            assertEquals(json.readTree("{\"user\":\"qx-27-2\"}"), body);
        }
    }

    @Test
    void skipsStopIfNoValidTaskWasReceived() throws IOException
    {
        OutputStream disconnected = OutputStream.nullOutputStream();
        disconnected.close();
        reply = "data: {\"event\":\"message\",\"task_id\":\"bad-id\",\"answer\":\"答复\"}\n\n";
        new DifyClient(settings).chat("qx-27-0", "问题", "", disconnected);
        assertEquals(List.of("POST /v1/chat-messages"), calls);
    }

    @Test
    void showsRetryHintForAnInterruptedReplyWithNoVisibleText() throws Exception
    {
        reply = "{\"data\":[{\"id\":\"" + FIRST
            + "\",\"query\":\"操作流程\",\"answer\":\"<think>中途停止</think>\"}],\"has_more\":false}";
        mvc.perform(get(ROOT + "/messages").param("conversationId", SESSION))
            .andExpect(jsonPath("$.data.items[0].answer").value("未收到完整回复，请重新提问。"));
    }

    @Test
    void hidesReasoningAndKeepsComparisonSymbols()
    {
        String answer = "<think>思考与计算 3 < 4</think>正常结果 < 5<THINK>内部信息</THINK>。";
        assertEquals("正常结果 < 5。", DifyReply.visible(answer));
        assertEquals("已知", DifyReply.visible("已知<think>未闭合"));
        assertEquals("前后", DifyReply.visible("前<tool_call>内部参数</tool_call>后"));
    }

    @Test
    void neverFollowsUpstreamRedirects() throws Exception
    {
        status = 302;
        mvc.perform(get(ROOT + "/conversations")).andExpect(jsonPath("$.code").value(503));
        assertEquals(1, calls.size());
    }

    @Test
    void handlesInvalidJsonAndConfigurationWithoutReturningSensitiveDetails() throws Exception
    {
        mvc.perform(post(ROOT + "/chat").contentType("application/json").accept("text/event-stream", "application/json")
                .content("{\"query\":"))
            .andExpect(jsonPath("$.code").value(400));
        status = 401;
        reply = "内部诊断";
        mvc.perform(get(ROOT + "/conversations"))
            .andExpect(jsonPath("$.code").value(503))
            .andExpect(result -> assertFalse(result.getResponse().getContentAsString(UTF_8).contains("内部")));
        assertFalse(chat("{\"query\":\"测试\"}").contains("内部"));
    }

    @Test
    void rejectsUserSuppliedIdentityAndChecksBoundsBeforeCallingDify() throws Exception
    {
        assertTrue(chat("{\"query\":\"问题\",\"user\":\"qx-1-7\"}").contains("\"error\""));
        assertTrue(chat("{\"query\":\"   \"}").contains("\"error\""));
        assertTrue(chat("{\"query\":\"" + "问".repeat(1001) + "\"}").contains("\"error\""));
        mvc.perform(get(ROOT + "/messages").param("conversationId", "bad"))
            .andExpect(jsonPath("$.code").value(400));
        mvc.perform(get(ROOT + "/conversations").param("limit", "101"))
            .andExpect(jsonPath("$.code").value(400));
        assertTrue(calls.isEmpty());
    }

    @Test
    void contactDetailsAndDocumentNumbersStayOutOfDify() throws Exception
    {
        for (String input : List.of("电话 １３０-００００-００００", "体检号对应邮箱 demo@example.invalid",
                "身份证 " + "000000" + "19500101" + "000X", "明细 https://example.invalid/report"))
        {
            String result = chat("{\"query\":\"" + input + "\"}");
            assertTrue(result.contains("请移除"));
            assertFalse(result.contains(input));
        }
        assertTrue(calls.isEmpty());
    }

    @Test
    void reportsTruncatedAndFailedStreamsWithoutUpstreamDetails() throws Exception
    {
        for (String value : List.of("data: {\"event\":\"error\",\"message\":\"内部异常\"}\n\n",
            "data: {\"event\":\"message\",\"answer\":\"<think>内部异常\"}\n\n", "data: 内部异常\n\n"))
        {
            reply = value;
            String sse = chat("{\"query\":\"测试\"}");
            assertTrue(sse.contains("\"error\""));
            assertFalse(sse.contains("内部"));
            assertFalse(body.has("conversation_id"));
        }
        settings.setApiKey("");
        assertTrue(chat("{\"query\":\"测试\"}").contains("配置"));
        assertEquals(3, calls.size());
    }

    @Test
    void returnsLatestSessionsAndHistoryInOriginalChronologicalOrder() throws Exception
    {
        reply = "{\"has_more\":true,\"data\":[{\"id\":\"" + SESSION + "\",\"name\":\"资料\",\"inputs\":{}}]}";
        mvc.perform(get(ROOT + "/conversations").param("lastId", SESSION))
            .andExpect(jsonPath("$.code").value(200))
            .andExpect(jsonPath("$.data.hasMore").value(true))
            .andExpect(jsonPath("$.data.items[0].name").value("资料"))
            .andExpect(jsonPath("$.data.items[0].inputs").doesNotExist());
        assertTrue(calls.get(0).contains("last_id=" + SESSION));
        assertTrue(calls.get(0).contains("limit=20"));
        staff.setPermissions(Set.of("nursing:assistant:chat", "nursing:assistant:basic"));
        reply = history();
        mvc.perform(get(ROOT + "/messages").param("conversationId", SESSION).param("firstId", FIRST))
            .andExpect(jsonPath("$.data.items[0].id").value(FIRST))
            .andExpect(jsonPath("$.data.items[0].answer").value("公开答复"))
            .andExpect(jsonPath("$.data.items[0].sources[0]").value("照护手册"))
            .andExpect(jsonPath("$.data.items[1].id").value(LAST))
            .andExpect(jsonPath("$.data.items[1].error").doesNotExist());
        assertTrue(calls.get(1).contains("user=qx-27-2"));
        assertTrue(calls.get(1).contains("first_id=" + FIRST));
    }

    @Test
    void refusesDeletionWhenTheCurrentEmployeeCannotReadTheConversation() throws Exception
    {
        status = 404;
        reply = "内部异常";
        mvc.perform(delete(ROOT + "/conversations/" + SESSION)).andExpect(jsonPath("$.code").value(404));
        assertEquals(1, calls.size());
        assertTrue(calls.get(0).startsWith("GET /v1/messages?"));
        assertTrue(calls.get(0).contains("user=qx-27-0"));
        status = 200;
        reply = history();
        mvc.perform(delete(ROOT + "/conversations/" + SESSION)).andExpect(jsonPath("$.code").value(200));
        assertEquals("DELETE /v1/conversations/" + SESSION, calls.get(2));
        assertEquals("qx-27-0", body.path("user").asText());
    }

    private String history()
    {
        return "{\"has_more\":false,\"data\":[{\"id\":\"" + FIRST + "\",\"query\":\"问\","
            + "\"answer\":\"<think>推理</think>公开答复\",\"retriever_resources\":" + RESOURCES + "},"
            + "{\"id\":\"" + LAST + "\",\"query\":\"追问\",\"status\":\"error\",\"error\":\"内部异常\"}]}";
    }

    private String chat(String payload) throws Exception
    {
        return mvc.perform(post(ROOT + "/chat").contentType("application/json").content(payload))
            .andExpect(content().contentTypeCompatibleWith("text/event-stream"))
            .andReturn().getResponse().getContentAsString(UTF_8);
    }

    private JsonNode event(String line) throws IOException
    {
        assertTrue(line.startsWith("data: "));
        return json.readTree(line.substring(6));
    }
}
