package com.zzyl.nursing.assistant.data;

import com.zzyl.common.core.domain.model.LoginUser;
import com.zzyl.nursing.assistant.AssistantToolGuard;
import com.zzyl.nursing.assistant.DifyProperties;
import com.zzyl.nursing.assistant.data.mapper.AssistantDataMapper;
import com.zzyl.nursing.assistant.data.mapper.AssistantWorkMapper;
import com.zzyl.nursing.assistant.mapper.AssistantAccessMapper;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

class AssistantLookupTest
{
    private final AssistantDataMapper residents = mock(AssistantDataMapper.class);
    private final AssistantWorkMapper work = mock(AssistantWorkMapper.class);
    private final AssistantAccessMapper access = mock(AssistantAccessMapper.class);
    private final LocalDateTime now = LocalDateTime.parse("2028-02-29T00:05:00");
    private final LoginUser staff = new LoginUser();
    private MockMvc mvc;

    @BeforeEach
    void setup()
    {
        var properties = new DifyProperties();
        properties.setWorkflowToken("test");
        var clock = Clock.fixed(Instant.parse("2028-02-28T16:05:00Z"), ZoneOffset.UTC);
        mvc = MockMvcBuilders.standaloneSetup(new AssistantDataController(
            new AssistantToolGuard(properties, access), new AssistantDataService(residents),
            new AssistantWorkService(work, clock))).build();
        staff.setUserId(27L);
        staff.setPermissions(Set.of("nursing:assistant:chat"));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(staff, null, List.of()));
    }

    @AfterEach
    void clear()
    {
        SecurityContextHolder.clearContext();
    }

    @Test
    void signedInLookupUsesOwnPermissionsAndRechecksRevocation() throws Exception
    {
        var request = post("/nursing/assistant/lookup/alerts").contentType("application/json")
            .header("X-Qixun-User", "qx-1-127").content("{\"keyword\":\"全部\"}");
        mvc.perform(request).andExpect(jsonPath("$.code").value(403));
        staff.setPermissions(Set.of("nursing:assistant:chat", "nursing:assistant:alerts", "nursing:alertData:list"));
        when(access.allowed(27L, "nursing:assistant:alerts")).thenReturn(true, false);
        when(access.allowed(27L, "nursing:alertData:list")).thenReturn(true);
        mvc.perform(request).andExpect(jsonPath("$.code").value(200)).andExpect(jsonPath("$.data.items", hasSize(0)));
        mvc.perform(request).andExpect(jsonPath("$.code").value(403));
        verify(work).alerts(27L, null, 21);
        verifyNoMoreInteractions(work);
    }

    @Test
    void callbackCannotUseLoginAndNeverWidensAnInvalidId() throws Exception
    {
        var request = post("/nursing/assistant/tools/contracts").contentType("application/json")
            .content("{\"keyword\":\"测试同名\"}");
        mvc.perform(request).andExpect(jsonPath("$.code").value(403));
        when(access.allowed(27L, "nursing:assistant:contracts")).thenReturn(true);
        when(access.allowed(27L, "nursing:checkIn:query")).thenReturn(true);
        request.header("X-Qixun-Token", "test").header("X-Qixun-User", "qx-27-32");
        mvc.perform(request).andExpect(jsonPath("$.code").value(400));
        mvc.perform(request.content("{\"keyword\":\"0\"}")).andExpect(jsonPath("$.code").value(400));
        verifyNoInteractions(work);
        when(work.contracts(7L, now, now.toLocalDate().plusDays(30).atStartOfDay(), 21))
            .thenReturn(Collections.nCopies(21, Map.of("elderName", "合成甲")));
        mvc.perform(request.content("{\"keyword\":\"7\"}"))
            .andExpect(jsonPath("$.data.items", hasSize(20)))
            .andExpect(jsonPath("$.data.hasMore").value(true))
            .andExpect(jsonPath("$.data.items[0].elderName").value("合**"));
    }

    @Test
    void managerScopeCannotBeInferredFromOldConversationAndDatesUseShanghai() throws Exception
    {
        when(access.allowed(27L, "nursing:assistant:tasks")).thenReturn(true);
        when(access.allowed(27L, "nursing:care:list")).thenReturn(true);
        when(access.allowed(27L, "nursing:care:manage")).thenReturn(true, false);
        var request = post("/nursing/assistant/tools/tasks").contentType("application/json")
            .header("X-Qixun-Token", "test").content("{\"keyword\":\"全部\"}");
        mvc.perform(request.header("X-Qixun-User", "qx-27-8")).andExpect(jsonPath("$.code").value(403));
        var manager = post("/nursing/assistant/tools/tasks").contentType("application/json")
            .header("X-Qixun-Token", "test").header("X-Qixun-User", "qx-27-72").content("{\"keyword\":\"全部\"}");
        mvc.perform(manager).andExpect(jsonPath("$.data.date").value("2028-02-29"));
        mvc.perform(manager).andExpect(jsonPath("$.code").value(403));
        verify(work).tasks(27L, true, null, now, now.toLocalDate().atStartOfDay(),
            now.toLocalDate().plusDays(1).atStartOfDay(), 21);
        verifyNoMoreInteractions(work);
    }

    @Test
    void lookupSharesDisambiguationAndUsesResolvedIdForTheNextTurn() throws Exception
    {
        staff.setPermissions(Set.of("nursing:assistant:chat", "nursing:assistant:health"));
        when(access.allowed(27L, "nursing:assistant:health")).thenReturn(true);
        when(residents.candidates(null, "测试同名", 6)).thenReturn(List.of(
            Map.of("id", 7L, "name", "测试同名"), Map.of("id", 9L, "name", "测试同名")));
        var request = post("/nursing/assistant/lookup/health").contentType("application/json");
        mvc.perform(request.content("{\"keyword\":\"测试同名\"}"))
            .andExpect(jsonPath("$.data.candidates", hasSize(2))).andExpect(jsonPath("$.data.id").doesNotExist());
        verify(residents, never()).health(anyLong());
        when(residents.candidates(9L, null, 6)).thenReturn(List.of(Map.of("id", 9L, "name", "测试同名")));
        mvc.perform(request.content("{\"keyword\":\"9\"}")).andExpect(jsonPath("$.data.id").value(9));
        verify(residents).health(9L);
    }
}
