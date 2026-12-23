package com.zzyl.nursing.health;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpServer;
import com.zzyl.common.exception.ServiceException;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.mock.env.MockEnvironment;

class QianfanClientTest
{
    private final ObjectMapper json = new ObjectMapper();
    private HttpServer server;
    private volatile String authorization;
    private volatile JsonNode request;

    @AfterEach
    void stop()
    {
        if (server != null) server.stop(0);
    }

    private QianfanClient localClient(int status, String response) throws IOException
    {
        return new QianfanClient("test", startServer(status, response), "demo");
    }

    private String startServer(int status, String response) throws IOException
    {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v2/chat/completions", exchange -> {
            authorization = exchange.getRequestHeaders().getFirst("Authorization");
            request = json.readTree(exchange.getRequestBody());
            byte[] body = response.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/v2";
    }

    private ObjectNode report()
    {
        ObjectNode data = json.createObjectNode();
        data.put("totalCheckDate", "2024-02-29").put("summarize", "教学样例");
        data.putObject("healthAssessment").put("riskLevel", "caution").put("healthIndex", 79.55);
        data.putObject("riskDistribution").put("healthy", 80).put("caution", 20)
            .put("risk", 0).put("danger", 0).put("severeDanger", 0);
        data.putObject("systemScore").put("breathingSystem", 70).put("digestiveSystem", 90)
            .put("endocrineSystem", 80).put("immuneSystem", 82).put("circulatorySystem", 76)
            .put("urinarySystem", 100).put("motionSystem", 72).put("senseSystem", 83);
        data.putArray("abnormalData").addObject().put("conclusion", "偏高").put("examinationItem", "教学指标")
            .put("result", "4").put("referenceValue", "1-3").put("unit", "-")
            .put("interpret", "高于参考值").put("advice", "请复核");
        return data;
    }

    private String completion(String content, String reason) throws IOException
    {
        return json.writeValueAsString(Map.of("choices", List.of(
            Map.of("finish_reason", reason, "message", Map.of("content", content)))));
    }

    @ParameterizedTest
    @CsvSource({ ", , ernie-5.5-flash-preview", "custom, , custom", "custom, explicit, explicit" })
    void resolvesModelFromIsolatedConfiguration(String envModel, String propertyModel, String expected) throws IOException
    {
        String url = startServer(200, completion(report().toString(), "stop"));
        MockEnvironment env = new MockEnvironment().withProperty("ZZYL_QIANFAN_API_KEY", "test")
            .withProperty("ZZYL_QIANFAN_BASE_URL", url);
        if (envModel != null) env.setProperty("ZZYL_QIANFAN_MODEL", envModel);
        if (propertyModel != null) env.setProperty("baidu.qianfan.model", propertyModel);
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext())
        {
            context.setEnvironment(env);
            context.register(QianfanClient.class);
            context.refresh();
            context.getBean(QianfanClient.class).analyze("模拟报告");
            assertEquals(expected, request.path("model").asText());
        }
    }

    @Test
    void sendsSeparateMessagesAndReadsStructuredReport() throws IOException
    {
        ObjectNode data = report();
        QianfanClient client = localClient(200, completion(data.toString(), "stop"));
        HealthReport result = client.analyze("模拟报告\n第二行");
        assertEquals("Bearer test", authorization);
        assertEquals("demo", request.path("model").asText());
        assertEquals("json_object", request.at("/response_format/type").asText());
        assertEquals("system", request.at("/messages/0/role").asText());
        assertTrue(request.at("/messages/0/content").asText().contains("riskDistribution"));
        assertEquals("模拟报告\n第二行", request.at("/messages/1/content").asText());
        assertEquals(new BigDecimal("79.55"), result.getHealthScore());
        assertEquals("caution", result.getRiskLevel());
        assertEquals("2024-02-29", result.getTotalCheckDate());
        assertEquals("教学样例", result.getReportSummary());
        assertEquals(data.get("riskDistribution"), json.readTree(result.getDiseaseRisk()));
        assertEquals(data.get("abnormalData"), json.readTree(result.getAbnormalAnalysis()));
        assertEquals(data.get("systemScore"), json.readTree(result.getSystemScore()));
    }

    @Test
    void rejectsInvalidOrIncompleteIndicators()
    {
        assertThrows(ServiceException.class, () -> new HealthReport(report().put("totalCheckDate", "2023-02-29")));
        assertThrows(ServiceException.class, () -> new HealthReport(report().put("summarize", " ")));
        assertThrows(ServiceException.class, () -> new HealthReport(report().putNull("abnormalData")));
        invalid("healthAssessment", "riskLevel", "other");
        invalid("healthAssessment", "healthIndex", "80");
        invalid("healthAssessment", "healthIndex", -1);
        invalid("healthAssessment", "healthIndex", 100.01);
        invalid("riskDistribution", "healthy", 60);
        invalid("riskDistribution", "healthy", 79.999);
        invalid("riskDistribution", "danger", null);
        invalid("systemScore", "breathingSystem", 90.5);
        invalid("systemScore", "senseSystem", 110);
        ObjectNode data = report();
        ((ObjectNode) data.at("/abnormalData/0")).remove("advice");
        assertThrows(ServiceException.class, () -> new HealthReport(data));
        data.putArray("abnormalData");
        assertEquals("[]", new HealthReport(data).getAbnormalAnalysis());
    }

    private void invalid(String parent, String field, Object value)
    {
        ObjectNode data = report();
        ((ObjectNode) data.get(parent)).set(field, json.valueToTree(value));
        assertThrows(ServiceException.class, () -> new HealthReport(data), field);
    }

    @Test
    void rejectsTruncationEvenWhenJsonLooksValid() throws IOException
    {
        QianfanClient client = localClient(200, completion(report().toString(), "length"));
        assertThrows(ServiceException.class, () -> client.analyze("样例"));
    }

    @Test
    void rejectsTrailingTextWithoutEchoingIt() throws IOException
    {
        QianfanClient client = localClient(200, completion(report() + "模型原文", "stop"));
        ServiceException failure = assertThrows(ServiceException.class, () -> client.analyze("样例"));
        assertFalse(failure.getMessage().contains("模型原文"));
    }

    @Test
    void hidesProviderErrors() throws IOException
    {
        QianfanClient client = localClient(403, "私密信息");
        ServiceException failure = assertThrows(ServiceException.class, () -> client.analyze("样例"));
        assertTrue(failure.getMessage().contains("鉴权失败"));
        assertFalse(failure.getMessage().contains("私密信息"));
    }

    @Test
    void checksConfigurationAtInvocation() throws IOException
    {
        QianfanClient blank = new QianfanClient("", "https://example.invalid/v2/", "demo");
        assertTrue(assertThrows(ServiceException.class, () -> blank.analyze("样例")).getMessage().contains("API Key"));
        QianfanClient remote = new QianfanClient("test", "http://example.invalid/v2/", "demo");
        assertTrue(assertThrows(ServiceException.class, () -> remote.analyze("样例")).getMessage().contains("HTTPS"));
    }
}
