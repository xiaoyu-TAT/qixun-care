package com.zzyl.nursing.care;

import com.github.pagehelper.PageHelper;
import com.zzyl.common.core.domain.entity.SysUser;
import com.zzyl.common.core.domain.model.LoginUser;
import com.zzyl.framework.web.service.PermissionService;
import com.zzyl.nursing.task.CareTaskJob;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringJUnitWebConfig(CarePermissionTest.Config.class)
class CarePermissionTest
{
    private static final String LIST = "nursing:care:list";
    private static final String MANAGE = "nursing:care:manage";
    private static final String EXECUTE = "nursing:care:execute";
    private static final String ASSIGN = "/nursing/care/15/assign";
    private static final String FORM = "{\"userId\":8,\"version\":2}";

    @TestConfiguration
    @EnableMethodSecurity
    @Import({PermissionService.class, CareController.class, CareFamilyController.class})
    static class Config {}

    @MockBean private CareFamilyService family;
    @Autowired private CareFamilyController familyController;
    @MockBean private CareOperations operations;
    @MockBean private CareTaskJob job;
    @Autowired private CareController controller;
    private MockMvc mvc;

    @BeforeEach
    void setup()
    {
        mvc = MockMvcBuilders.standaloneSetup(controller, familyController)
            .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
            .setControllerAdvice(new CareExceptionHandler())
            .defaultRequest(get("/").accept("application/json")).build();
    }

    private void login(String... permissions)
    {
        SysUser user = new SysUser(7L);
        user.setUserName("合成员工");
        LoginUser login = new LoginUser(7L, 1L, user, Set.of(permissions));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(login, null));
    }

    @AfterEach
    void clear()
    {
        PageHelper.clearPage();
        SecurityContextHolder.clearContext();
    }

    @Test
    void onlyManagersWithListPermissionCanAssignOrGenerate() throws Exception
    {
        for (String permission : new String[] { LIST, MANAGE, EXECUTE })
        {
            login(permission);
            mvc.perform(put(ASSIGN).contentType("application/json").content(FORM)).andExpect(jsonPath("$.code").value(403));
            mvc.perform(post("/nursing/care/generate")).andExpect(jsonPath("$.code").value(403));
        }
        verifyNoInteractions(job, operations);
        login(LIST, MANAGE);
        mvc.perform(put(ASSIGN).contentType("application/json").content(FORM)).andExpect(jsonPath("$.code").value(200));
        verify(operations).assign(eq(15L), eq(7L), argThat(form -> form.getUserId() == 8L && form.getVersion() == 2), any());
    }

    @Test
    void missingVersionAndUnknownFailuresNeverReachTheClientAsInternalDetails() throws Exception
    {
        login(LIST, MANAGE);
        mvc.perform(put(ASSIGN).contentType("application/json").content("{\"userId\":8}"))
            .andExpect(jsonPath("$.msg").value("请刷新列表后重新选择护理任务。"));
        verifyNoInteractions(operations);
        doThrow(new IllegalStateException("internal database instance")).when(operations).assign(any(), any(), any(), any());
        mvc.perform(put(ASSIGN).contentType("application/json").content(FORM))
            .andExpect(jsonPath("$.msg").value("护理服务暂时不可用，请稍后重试。若问题持续，请联系管理员。"));
    }

    @Test
    void executionUsesTheLoggedInNurseAndRequiresExplicitResult() throws Exception
    {
        String endpoint = "/nursing/care/15/execute";
        String data = "{\"version\":2,\"abnormal\":false,\"executorId\":8}";
        login(LIST, MANAGE);
        mvc.perform(put(endpoint).contentType("application/json").content(data)).andExpect(jsonPath("$.code").value(403));
        login(LIST, EXECUTE);
        mvc.perform(put(endpoint).contentType("application/json").content("{\"version\":2}"))
            .andExpect(jsonPath("$.msg").value("请选择正常完成或执行异常。"));
        verifyNoInteractions(operations);
        mvc.perform(put(endpoint).contentType("application/json").content(data)).andExpect(jsonPath("$.code").value(200));
        verify(operations).execute(eq(15L), eq(7L), any(), any());
    }

    @Test
    void listingUsesCurrentRoleAndRejectsInvalidFilters() throws Exception
    {
        String endpoint = "/nursing/care/list";
        login(EXECUTE);
        mvc.perform(get(endpoint)).andExpect(jsonPath("$.code").value(403));
        login(LIST, EXECUTE);
        mvc.perform(get(endpoint).param("shift", "5")).andExpect(jsonPath("$.msg").value("请重新选择班次。"));
        verifyNoInteractions(operations);
        mvc.perform(get(endpoint).param("view", "incoming").param("manager", "true"))
            .andExpect(jsonPath("$.rows").isArray()).andExpect(jsonPath("$.total").value(0));
        verify(operations).list(any(), eq(7L), eq(false), any());
    }

    @Test
    void onlyMemberIdentityCanReadFamilyFeedback() throws Exception
    {
        String url = "/member/care/15/feedback";
        login(LIST, MANAGE, EXECUTE);
        mvc.perform(get(url)).andExpect(jsonPath("$.code").value(403));
        mvc.perform(get("/member/care/15/week")).andExpect(jsonPath("$.code").value(403));
        verifyNoInteractions(family);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
            44L, null, List.of(new SimpleGrantedAuthority("MEMBER"))));
        mvc.perform(get(url).param("member", "45")).andExpect(jsonPath("$.code").value(200));
        verify(family).feedback(eq(44L), eq(15L), isNull(), eq(1), any());
        mvc.perform(get("/member/care/15/week")).andExpect(jsonPath("$.code").value(200));
        verify(family).week(eq(44L), eq(15L), isNull(), any());
    }
}
