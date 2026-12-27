package com.zzyl.nursing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zzyl.nursing.dto.NursingPlanDto;
import com.zzyl.nursing.vo.NursingPlanVo;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.cache.NursingLookupCache;
import com.zzyl.nursing.controller.NursingPlanController;
import com.zzyl.nursing.domain.NursingLevel;
import com.zzyl.nursing.domain.NursingPlan;
import com.zzyl.nursing.domain.NursingProjectPlan;
import com.zzyl.nursing.mapper.NursingLevelMapper;
import com.zzyl.nursing.mapper.NursingPlanMapper;
import com.zzyl.nursing.service.INursingPlanService;
import com.zzyl.nursing.service.impl.NursingLevelServiceImpl;
import com.zzyl.nursing.service.impl.NursingPlanServiceImpl;

class NursingPlanTest
{
    private final NursingPlanMapper mapper = mock(NursingPlanMapper.class);
    private final NursingPlanServiceImpl service = new NursingPlanServiceImpl(mapper, mock(NursingLookupCache.class));

    private NursingProjectPlan item(long id, int cycle, int frequency, String time)
    {
        NursingProjectPlan project = new NursingProjectPlan();
        project.setProjectId(id);
        project.setExecuteCycle(cycle);
        project.setExecuteFrequency(frequency);
        project.setExecuteTime(time);
        return project;
    }

    @Test
    void activePlansRejectEachAmbiguousRowBeforeWriting()
    {
        NursingPlan plan = new NursingPlan();
        plan.setStatus(1);
        for (NursingProjectPlan invalid : List.of(item(42, 0, 2, "08:00"),
            item(42, 1, 2, "2/02@08:00"), item(42, 2, 2, "31@08:00,31@8:00:00"), item(42, 0, 1, "午饭后")))
        {
            plan.setNursingProjectPlanList(List.of(item(5, 2, 2, "1/31@08:00"), invalid));
            ServiceException error = assertThrows(ServiceException.class, () -> service.insertNursingPlan(plan));
            assertTrue(error.getMessage().contains("第2项") && error.getMessage().contains("42"), error.getMessage());
            plan.setId(12L);
            assertThrows(ServiceException.class, () -> service.updateNursingPlan(plan));
        }
        verifyNoInteractions(mapper);
    }

    @Test
    void disabledPlanKeepsFreeTextExactly()
    {
        NursingPlan plan = new NursingPlan();
        plan.setId(12L);
        plan.setStatus(0);
        NursingProjectPlan old = item(42, 0, 2, "  早晚各一次  ");
        plan.setNursingProjectPlanList(List.of(old));
        when(mapper.updateById(plan)).thenReturn(1);
        service.updateNursingPlan(plan);
        verify(mapper).saveProjects(12L, List.of(old), null);
        assertEquals("  早晚各一次  ", old.getExecuteTime());
    }

    @Test
    void enablingWithoutRowsChecksLockedDetailsAndKeepsMetadata()
    {
        NursingPlan stored = new NursingPlan();
        stored.setId(12L);
        stored.setPlanName("合成计划");
        stored.setSortNo(19);
        stored.setRemark("原备注");
        NursingProjectPlan old = item(42, 0, 2, "餐后一次");
        stored.setNursingProjectPlanList(List.of(old));
        when(mapper.lockPlanDetail(12L)).thenReturn(stored);
        for (String name : new String[] { null, "合成计划" })
        {
            NursingPlan update = new NursingPlan();
            update.setId(12L);
            update.setPlanName(name);
            update.setStatus(1);
            assertTrue(assertThrows(ServiceException.class, () -> service.updateNursingPlan(update))
                .getMessage().contains("42"));
        }
        verify(mapper, never()).updateById(any(NursingPlan.class));
        assertEquals("餐后一次", old.getExecuteTime());
        NursingPlan toggle = new NursingPlan();
        toggle.setId(12L);
        toggle.setStatus(1);
        old.setExecuteTime("08:00、18:00");
        when(mapper.updateById(toggle)).thenReturn(1);
        assertEquals(1, service.updateNursingPlan(toggle));
        assertEquals("原备注", toggle.getRemark());
        assertEquals(19, toggle.getSortNo());
        assertEquals("合成计划", toggle.getPlanName());
        verify(mapper, never()).deleteRemovedProjects(any(), any());
        verify(mapper, never()).saveProjects(any(), any(), any());
    }

    @Test
    void statusOnlyCanBeSubmittedAndPreviewNeverWrites() throws Exception
    {
        var writer = mock(INursingPlanService.class);
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new NursingPlanController(writer)).build();
        when(writer.updateNursingPlan(any())).thenReturn(1);
        mvc.perform(put("/nursing/plan").contentType(MediaType.APPLICATION_JSON)
            .content("{\"id\":12,\"status\":1}")).andExpect(status().isOk()).andExpect(jsonPath("$.code").value(200));
        mvc.perform(post("/nursing/plan").contentType(MediaType.APPLICATION_JSON)
            .content("{\"id\":12,\"status\":1}")).andExpect(status().isBadRequest());
        mvc.perform(post("/nursing/plan/preview").contentType(MediaType.APPLICATION_JSON)
            .content("{\"executeCycle\":0,\"executeFrequency\":2,\"executeTime\":\"18:00、08:00\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.days.length()").value(3))
            .andExpect(jsonPath("$.data.days[0].times[0]").value("08:00"));
        verify(writer).updateNursingPlan(any());
        verifyNoMoreInteractions(writer);
    }

    @Test
    void missingDetailsPreserveExistingItemsButEmptyListClearsThem()
    {
        NursingPlan plan = new NursingPlan();
        plan.setId(12L);
        when(mapper.updateById(plan)).thenReturn(1);
        service.updateNursingPlan(plan);
        verify(mapper, never()).deleteRemovedProjects(any(), any());

        plan.setNursingProjectPlanList(List.of());
        service.updateNursingPlan(plan);
        verify(mapper).deleteRemovedProjects(12L, List.of());
        verify(mapper, never()).saveProjects(any(), any(), any());
    }

    @Test
    void rejectsDuplicateProjectBeforeReplacingDetails()
    {
        NursingPlan plan = new NursingPlan();
        plan.setId(12L);
        NursingProjectPlan item = new NursingProjectPlan();
        item.setProjectId(5L);
        plan.setNursingProjectPlanList(List.of(item, item));
        when(mapper.updateById(plan)).thenReturn(1);
        assertThrows(ServiceException.class, () -> service.updateNursingPlan(plan));
        verify(mapper, never()).deleteRemovedProjects(any(), any());
    }

    @Test
    void bindsNewDetailsToTheGeneratedPlanAndCurrentOperator()
    {
        NursingPlan plan = new NursingPlan();
        plan.setCreateBy("4");
        NursingProjectPlan item = new NursingProjectPlan();
        item.setPlanId(99L);
        item.setProjectId(5L);
        plan.setNursingProjectPlanList(List.of(item));
        when(mapper.insert(plan)).thenAnswer(invocation -> {
            plan.setId(12L);
            return 1;
        });
        service.insertNursingPlan(plan);
        verify(mapper).saveProjects(12L, List.of(item), "4");
    }

    @Test
    void rejectsZeroFrequencyInNestedRequest() throws Exception
    {
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new NursingPlanController(service)).build();
        String json = "{\"planName\":\"日常护理\",\"status\":1,\"nursingProjectPlanList\":["
            + "{\"projectId\":5,\"executeTime\":\"08:00\",\"executeCycle\":0,\"executeFrequency\":0}]}";
        mvc.perform(post("/nursing/plan").contentType(MediaType.APPLICATION_JSON).content(json))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(mapper);
    }

    @Test
    void courseDetailUsesStringIdsAndPreservesOriginalAssociation()
    {
        NursingPlan plan = new NursingPlan();
        NursingProjectPlan item = new NursingProjectPlan();
        item.setProjectId(42L);
        item.setProjectName("助餐");
        item.setExecuteCycle(1);
        plan.setNursingProjectPlanList(List.of(item));
        NursingPlanVo detail = new NursingPlanVo(plan);
        assertEquals("42", detail.getProjectPlans().get(0).projectId);
        assertEquals("助餐", detail.getProjectPlans().get(0).projectName);
        assertEquals("1", detail.getProjectPlans().get(0).executeCycle);
        assertEquals(42L, detail.getNursingProjectPlanList().get(0).getProjectId());
    }

    @Test
    void newFieldTakesPriorityWhenSavingDetailWithBothFormats() throws Exception
    {
        ObjectMapper json = new ObjectMapper();
        for (String input : List.of(
                "{\"projectPlans\":[],\"nursingProjectPlanList\":[{\"projectId\":3}]}",
                "{\"nursingProjectPlanList\":[{\"projectId\":3}],\"projectPlans\":[]}"))
        {
            NursingPlan plan = json.readValue(input, NursingPlanDto.class).toPlan();
            assertEquals(List.of(), plan.getNursingProjectPlanList());
        }
    }

    @Test
    void duplicatePlanBindingReturnsBusinessError()
    {
        NursingLevelMapper levels = mock(NursingLevelMapper.class);
        NursingLevel level = new NursingLevel();
        level.setPlanId(12L);
        when(levels.insert(level)).thenThrow(new DuplicateKeyException("duplicate"));
        assertThrows(ServiceException.class, () -> new NursingLevelServiceImpl(levels, mock(NursingLookupCache.class)).insertNursingLevel(level));
    }
}
