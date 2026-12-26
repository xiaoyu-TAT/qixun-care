package com.zzyl.nursing.insights.brief;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import com.zzyl.nursing.assistant.DifyClient;
import com.zzyl.nursing.assistant.DifyProperties;
import com.zzyl.nursing.insights.brief.mapper.CareBriefMapper.Counts;
import java.net.InetSocketAddress;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;

class BriefSummaryTest
{
    private final ObjectMapper json = new ObjectMapper();
    private final DifyProperties settings = new DifyProperties();
    private final Counts counts = new Counts();
    private HttpServer server;
    private BriefSummary service;
    private volatile JsonNode request;
    private volatile String answer;
    private volatile boolean complete = true;

    @BeforeEach
    void start() throws Exception
    {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat-messages", exchange -> {
            request = json.readTree(exchange.getRequestBody());
            String stream = "data: {\"event\":\"agent_message\",\"answer\":\"<think>隐藏\"}\n\n"
                + "data: {\"event\":\"message\",\"answer\":" + json.writeValueAsString("</think>" + answer) + "}\n\n"
                + (complete ? "data: {\"event\":\"message_end\"}\n\n" : "");
            byte[] bytes = stream.getBytes(UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        settings.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/v1");
        settings.setApiKey("test");
        service = new BriefSummary(new DifyClient(settings));
        counts.setDone(4);
        counts.setAbnormal(1);
        counts.setLate(2);
        counts.setWaiting(5);
        counts.setOverdue(3);
        counts.setTransferring(1);
    }

    @AfterEach
    void stop()
    {
        server.stop(0);
    }

    @Test
    void modelOnlySelectsSupportedTopicsAndCannotHideOverdueOrAbnormal()
    {
        answer = "{\"focus\":[\"transferring\",\"late\"]}";
        var summary = service.arrange(counts, true);
        assertEquals("AI", summary.getSource());
        assertEquals(List.of("overdue","abnormal","transferring","late"), summary.getFocus());
        assertTrue(summary.getOverview().contains("4 项"));
        assertTrue(request.get("user").asText().matches("brief-[a-f0-9-]{36}"));
        String firstUser = request.get("user").asText();
        assertTrue(request.get("query").asText().contains("\"overdue\":3"));
        assertFalse(request.has("conversation_id"));
        assertEquals(0, request.get("inputs").size());
        service.arrange(counts, true);
        assertNotEquals(firstUser, request.get("user").asText());
    }

    @Test
    void invalidOrPartialAnswersFallBackWithoutUpstreamText()
    {
        for (String raw : List.of("模拟错误", "{\"focus\":[\"unassigned\"]}", "{\"focus\":[\"late\",\"late\"]}",
            "{\"focus\":[\"abnormal\"],\"note\":\"模拟错误\"}", "{\"focus\":[\"late\"]} {}",
            "{\"focus\":[\"late\"],\"focus\":[\"abnormal\"]}", "{\"focus\":[]}", "1".repeat(10000)))
        {
            answer = raw;
            var result = service.arrange(counts, true);
            assertEquals("FALLBACK", result.getSource());
            assertTrue(result.getFocus().contains("abnormal"));
            assertFalse(result.toString().contains("模拟错误"));
        }
        answer = "{\"focus\":[\"late\"]}";
        complete = false;
        assertEquals("FALLBACK", service.arrange(counts, true).getSource());
    }

    @Test
    void noCaseNoCallAndRecordsWorkWithoutConfiguration()
    {
        assertEquals("SYSTEM", service.arrange(new Counts(), false).getSource());
        assertEquals("SYSTEM", service.local(counts, true).getSource());
        assertNull(request);
        settings.setApiKey("");
        counts.setWaiting(0);
        counts.setOverdue(0);
        counts.setTransferring(0);
        var report = service.arrange(counts, false);
        assertEquals("FALLBACK", report.getSource());
        assertTrue(report.getOverview().contains("异常 1 项"));
        assertFalse(report.getOverview().contains("待执行"));
        assertNull(request);
    }
}
