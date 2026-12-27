package com.zzyl.nursing.assistant.data;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import java.io.InputStream;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.assistant.AssistantToolGuard;
import com.zzyl.nursing.assistant.data.mapper.AssistantDataMapper;

class AssistantDataTest
{
    private final AssistantToolGuard guard = mock(AssistantToolGuard.class);
    private final AssistantDataMapper mapper = mock(AssistantDataMapper.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(
        new AssistantDataController(guard, new AssistantDataService(mapper), mock(AssistantWorkService.class))).build();

    private ResultActions query(String path, String payload) throws Exception
    {
        return mvc.perform(post("/nursing/assistant/tools/" + path)
            .header("X-Qixun-Token", "test").header("X-Qixun-User", "staff")
            .contentType(MediaType.APPLICATION_JSON).content(payload));
    }

    @Test
    void deniedHealthRequestDoesNotReadAnyRecords() throws Exception
    {
        doThrow(new ServiceException("无权查询", 403)).when(guard).check("test", "staff", 4);
        query("health", "{\"keyword\":\"测试甲\"}")
            .andExpect(jsonPath("$.code").value(403)).andExpect(jsonPath("$.data").doesNotExist());
        verifyNoInteractions(mapper);
    }

    @Test
    void reservationWindowUsesLocalDayAndReportsTruncation() throws Exception
    {
        LocalDate date = LocalDate.of(2028, 2, 29);
        when(mapper.visits(date, date.plusDays(1), 21)).thenReturn(Collections.nCopies(21,
            Map.of("elderName", "测试甲", "visitTime", "2028-02-29 08:00", "visitorName", "访客乙")));
        query("reservations", "{\"date\":\"2028-02-29\"}").andExpect(jsonPath("$.data.items", hasSize(20)))
            .andExpect(jsonPath("$.data.items[0].visitorName").value("访**"))
            .andExpect(jsonPath("$.data.items[0].elderName").value("测**"))
            .andExpect(jsonPath("$.data.hasMore").value(true)).andExpect(jsonPath("$.msg", containsString("20")));
        verify(guard).check("test", "staff", 1);
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Shanghai"));
        query("reservations", "{\"date\":\"今天\"}").andExpect(jsonPath("$.data.date").value(today.toString()));
        query("reservations", "{\"date\":\"明天\"}")
            .andExpect(jsonPath("$.data.date").value(today.plusDays(1).toString()));
    }

    @Test
    void invalidQueriesFailBeforeAccessingTheDatabase() throws Exception
    {
        query("reservations", "{\"date\":\"2027-02-29\"}").andExpect(jsonPath("$.code").value(400));
        query("basic", "{\"keyword\":\" \"}").andExpect(jsonPath("$.code").value(400));
        query("basic", "{\"keyword\":\"99999999999999999999\"}").andExpect(jsonPath("$.code").value(400));
        query("health", "{\"keyword\":{}}").andExpect(jsonPath("$.code").value(400));
        verifyNoInteractions(mapper);
    }

    @Test
    void neverGuessWhichResidentWithTheSameNameWasRequested() throws Exception
    {
        when(mapper.candidates(null, "测试甲", 6)).thenReturn(List.of(
            Map.of("id", 7L, "name", "测试甲"), Map.of("id", 9L, "name", "测试甲")));
        query("health", "{\"keyword\":\" 测试甲 \"}")
            .andExpect(jsonPath("$.data.candidates", hasSize(2)))
            .andExpect(jsonPath("$.data.candidates[1].id").value(9))
            .andExpect(jsonPath("$.data.candidates[1].name").value("测**"))
            .andExpect(jsonPath("$.data.healthScore").doesNotExist());
        verify(mapper).candidates(null, "测试甲", 6);
        verifyNoMoreInteractions(mapper);
    }

    @Test
    void onlyReturnsBasicFieldsForAnExactMatch() throws Exception
    {
        when(mapper.candidates(7L, null, 6)).thenReturn(List.of(Map.of("id", 7L, "name", "测试甲")));
        when(mapper.basic(eq(7L), any())).thenReturn(Map.of("id", 7L, "name", "测试甲", "roomCode", "测试房"));
        query("basic", "{\"keyword\":\"7\"}").andExpect(jsonPath("$.data.roomCode").value("测试房"))
            .andExpect(jsonPath("$.data.name").value("测**"));
        verify(guard).check("test", "staff", 2);
        query("basic", "{\"keyword\":\"不在院\"}").andExpect(jsonPath("$.msg", containsString("在住")));
    }

    @Test
    void distinguishesMissingAssessmentAndSuppressesIdentifyingSummary() throws Exception
    {
        when(mapper.candidates(null, "测试甲", 6)).thenReturn(List.of(Map.of("id", 7L, "name", "测试甲")));
        when(mapper.health(7L)).thenReturn(null).thenReturn(Map.of("name", "测试甲",
            "healthScore", 80, "summary", "家庭住址为示例路"));
        query("health", "{\"keyword\":\"测试甲\"}").andExpect(jsonPath("$.msg", containsString("评估")))
            .andExpect(jsonPath("$.data.healthScore").doesNotExist());
        query("health", "{\"keyword\":\"测试甲\"}").andExpect(jsonPath("$.data.healthScore").value(80))
            .andExpect(jsonPath("$.data.summary").value("摘要含个人信息，请在院内查看评估详情。"));
    }

    @Test
    void limitsSummaryWithoutSplittingCharacters() throws Exception
    {
        String prefix = "测".repeat(119) + "𠮷";
        when(mapper.candidates(7L, null, 6)).thenReturn(List.of(Map.of("id", 7L, "name", "测试甲")));
        when(mapper.health(7L)).thenReturn(Map.of("summary", prefix + "应截断的长段落"));
        query("health", "{\"keyword\":\"7\"}").andExpect(jsonPath("$.data.summary").value(prefix + "…"));
    }

    @Test
    void mapperAcceptsOnlyOneLookupKeyAtATime() throws Exception
    {
        String path = "mapper/nursing/AssistantDataMapper.xml";
        Configuration configuration = new Configuration();
        try (InputStream xml = Resources.getResourceAsStream(path))
        {
            new XMLMapperBuilder(xml, configuration, path, configuration.getSqlFragments()).parse();
        }
        MappedStatement statement = configuration.getMappedStatement(AssistantDataMapper.class.getName() + ".candidates");
        assertEquals(List.of("id", "limit"), lookupParameters(statement, Map.of("id", 7L, "limit", 6)));
        assertEquals(List.of("name", "limit"), lookupParameters(statement, Map.of("name", "测试甲", "limit", 6)));
    }

    private List<String> lookupParameters(MappedStatement statement, Map<String, Object> args)
    {
        return statement.getBoundSql(args).getParameterMappings().stream()
            .map(ParameterMapping::getProperty).collect(Collectors.toList());
    }

    @Test
    void doesNotExposeDatabaseFailure() throws Exception
    {
        when(mapper.candidates(1L, null, 6)).thenThrow(new IllegalStateException("synthetic failure"));
        query("basic", "{\"keyword\":\"1\"}").andExpect(content().json(
            "{\"code\":500,\"msg\":\"服务暂时不可用，请稍后重试。若问题持续，请联系管理员。\"}", true));
    }
}
