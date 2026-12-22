package com.zzyl.nursing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import com.zzyl.nursing.service.impl.NursingLevelServiceImpl;
import com.zzyl.nursing.service.impl.NursingPlanServiceImpl;

class NursingPlanTest
{
    private final NursingPlanMapper mapper = mock(NursingPlanMapper.class);
    private final NursingPlanServiceImpl service = new NursingPlanServiceImpl(mapper, mock(NursingLookupCache.class));

    @Test
    void missingDetailsPreserveExistingItemsButEmptyListClearsThem()
    {
        NursingPlan plan = new NursingPlan();
        plan.setId(12L);
        when(mapper.updateNursingPlan(plan)).thenReturn(1);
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
        when(mapper.updateNursingPlan(plan)).thenReturn(1);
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
        when(mapper.insertNursingPlan(plan)).thenAnswer(invocation -> {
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
        when(levels.insertNursingLevel(level)).thenThrow(new DuplicateKeyException("duplicate"));
        assertThrows(ServiceException.class, () -> new NursingLevelServiceImpl(levels, mock(NursingLookupCache.class)).insertNursingLevel(level));
    }
}
