package com.zzyl.nursing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.cache.NursingLookupCache;
import com.zzyl.common.utils.PageUtils;
import com.zzyl.nursing.controller.NursingProjectController;
import com.zzyl.nursing.domain.NursingProject;
import com.zzyl.nursing.mapper.NursingProjectMapper;
import com.zzyl.nursing.service.impl.NursingProjectServiceImpl;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class NursingProjectTest
{
    private final NursingProjectMapper mapper = mock(NursingProjectMapper.class);
    private final NursingProjectServiceImpl service = new NursingProjectServiceImpl(mapper, mock(NursingLookupCache.class));

    @Test
    void duplicateNameReturnsBusinessError()
    {
        NursingProject item = new NursingProject();
        item.setName(" 助餐 ");
        assertEquals("助餐", item.getName());
        when(mapper.insert(item)).thenThrow(new DuplicateKeyException("duplicate"));
        assertEquals("护理项目名称已存在",
            assertThrows(ServiceException.class, () -> service.insertNursingProject(item)).getMessage());
    }

    @Test
    void publicProjectLookupRechecksStatusButAdminCanStillReadDisabledItems()
    {
        NursingProject item = new NursingProject();
        item.setId(8L);
        item.setStatus(1);
        when(mapper.selectById(8L)).thenReturn(item);
        assertEquals(item, service.selectEnabledProjectById(8L));
        item.setStatus(0);
        assertNull(service.selectEnabledProjectById(8L));
        assertNull(service.selectEnabledProjectById(9L));
        assertEquals(item, service.selectNursingProjectById(8L));
    }

    @Test
    void listAndDetailUseDifferentResponseShapes() throws Exception
    {
        NursingProject item = new NursingProject();
        item.setId(84L);
        item.setName("助餐");
        when(mapper.selectNursingProjectList(any())).thenReturn(List.of(item));
        when(mapper.selectById(84L)).thenReturn(item);
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new NursingProjectController(service)).build();
        try
        {
            mvc.perform(get("/nursing/project/list").param("pageNum", "1").param("pageSize", "10"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.rows[0].name").value("助餐"))
                .andExpect(jsonPath("$.total").value(1));
        }
        finally
        {
            // 单元测试的模拟 Mapper 不经过分页拦截器。
            PageUtils.clearPage();
        }
        mvc.perform(get("/nursing/project/84")).andExpect(jsonPath("$.data.id").value(84));
        mvc.perform(get("/nursing/project/85")).andExpect(jsonPath("$.code").value(500));
    }

    @Test
    void rejectsInvalidProjectBeforeWriting() throws Exception
    {
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new NursingProjectController(service)).build();
        for (String payload : List.of("{\"name\":\" \",\"status\":1}",
            "{\"name\":\"洗头\",\"price\":-1,\"status\":1}", "{\"name\":\"助餐\",\"status\":3}"))
        {
            mvc.perform(post("/nursing/project").contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(mapper);
    }
}
