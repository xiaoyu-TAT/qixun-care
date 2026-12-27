package com.zzyl.nursing.assistant;

import com.zzyl.framework.config.properties.PermitAllUrlProperties;
import com.zzyl.framework.web.service.PermissionService;
import com.zzyl.nursing.assistant.data.AssistantDataController;
import com.zzyl.nursing.assistant.data.AssistantDataService;
import com.zzyl.nursing.assistant.data.AssistantWorkService;
import com.zzyl.nursing.assistant.mapper.AssistantAccessMapper;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/** 只加载助手路由和若依路径收集器，不连接数据库、登录服务或模型。 */
class AssistantRoutesTest
{
    @TestConfiguration
    @EnableWebMvc
    @EnableMethodSecurity
    static class Routes
    {
        @Bean
        AssistantDataController controller()
        {
            var guard = new AssistantToolGuard(new DifyProperties(), mock(AssistantAccessMapper.class));
            return new AssistantDataController(guard, mock(AssistantDataService.class), mock(AssistantWorkService.class));
        }

        @Bean
        PermissionService ss()
        {
            return mock(PermissionService.class);
        }
    }

    @Test
    void onlyExactWorkflowRoutesUseIndependentCredentials() throws Exception
    {
        SecurityContextHolder.clearContext();
        try (var context = new AnnotationConfigWebApplicationContext())
        {
            context.setServletContext(new MockServletContext());
            context.register(Routes.class, PermitAllUrlProperties.class);
            context.refresh();
            var urls = context.getBean(PermitAllUrlProperties.class).getUrls();
            assertEquals(Set.of("/nursing/assistant/tools/tasks", "/nursing/assistant/tools/alerts",
                "/nursing/assistant/tools/contracts"), Set.copyOf(urls));
            var mvc = MockMvcBuilders.webAppContextSetup(context).build();
            for (String path : urls)
            {
                mvc.perform(post(path).contentType("application/json").accept("application/json").content("{\"keyword\":\"全部\"}"))
                    .andExpect(jsonPath("$.code").value(403));
            }
            var lookup = post("/nursing/assistant/lookup/tasks").contentType("application/json")
                .accept("application/json").content("{\"keyword\":\"全部\"}");
            mvc.perform(lookup).andExpect(jsonPath("$.code").value(401));
            SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("合成员工", null, Set.of()));
            mvc.perform(lookup).andExpect(jsonPath("$.code").value(403));
            verify(context.getBean(PermissionService.class)).hasPermi("nursing:assistant:chat");
        }
        finally
        {
            SecurityContextHolder.clearContext();
        }
    }
}
