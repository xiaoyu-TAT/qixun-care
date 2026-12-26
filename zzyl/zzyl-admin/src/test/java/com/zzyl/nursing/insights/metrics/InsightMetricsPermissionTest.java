package com.zzyl.nursing.insights.metrics;

import com.zzyl.common.core.domain.entity.SysUser;
import com.zzyl.common.core.domain.model.LoginUser;
import com.zzyl.framework.web.service.PermissionService;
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
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringJUnitWebConfig(InsightMetricsPermissionTest.Config.class)
class InsightMetricsPermissionTest
{
    private static final String VIEW = "nursing:insights:list";
    private static final String CARE = "nursing:care:list";
    private static final String MANAGE = "nursing:care:manage";
    private static final String OPERATIONS = "nursing:insights:operations";
    private static final String HEALTH_PATH = "/nursing/insights/health";
    private static final String OPS_PATH = "/nursing/insights/operations";

    @TestConfiguration
    @EnableMethodSecurity
    @Import({PermissionService.class, InsightMetricsController.class})
    static class Config {}

    @MockBean private HealthMetrics health;
    @MockBean private OperationsMetrics operations;
    @Autowired private InsightMetricsController controller;
    private MockMvc mvc;

    @BeforeEach
    void setup()
    {
        mvc = MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new MetricsExceptionHandler()).defaultRequest(get("/").accept("application/json")).build();
    }

    @AfterEach
    void clear()
    {
        SecurityContextHolder.clearContext();
    }

    private void login(String... rights)
    {
        SysUser user = new SysUser(7L);
        user.setUserName("测试员工");
        var login = new LoginUser(7L, 1L, user, Set.of(rights));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(login, null));
    }

    @Test
    void bothHealthPermissionsAreRequiredAndCallerCannotSupplyIdentityOrScope() throws Exception
    {
        for (String right : new String[] { VIEW, CARE })
        {
            login(right);
            mvc.perform(get(HEALTH_PATH)).andExpect(jsonPath("$.code").value(403));
        }
        verifyNoInteractions(health);
        login(VIEW, CARE);
        mvc.perform(get(HEALTH_PATH).param("user", "8").param("manager", "true"))
            .andExpect(jsonPath("$.code").value(200)).andExpect(jsonPath("$.data").isArray())
            .andExpect(header().string("Cache-Control", "no-store"));
        verify(health).residents(eq(7L), eq(false), any());
        mvc.perform(get(HEALTH_PATH).param("checkInId", "8").param("manager", "true"))
            .andExpect(jsonPath("$.code").value(200));
        verify(health).report(eq(7L), eq(false), eq(8L), argThat(w -> w.getDays() == 7));
        login(VIEW, CARE, MANAGE);
        mvc.perform(get(HEALTH_PATH).param("checkInId", "8").param("days", "30"))
            .andExpect(jsonPath("$.code").value(200));
        verify(health).report(eq(7L), eq(true), eq(8L), argThat(w -> w.getDays() == 30));
    }

    @Test
    void allFourPermissionsAreRequiredToAccessOperations() throws Exception
    {
        for (String[] rights : new String[][] { { VIEW, CARE, MANAGE }, { VIEW, CARE, OPERATIONS },
            { VIEW, MANAGE, OPERATIONS }, { CARE, MANAGE, OPERATIONS } })
        {
            login(rights);
            mvc.perform(get(OPS_PATH)).andExpect(jsonPath("$.code").value(403));
        }
        verifyNoInteractions(operations);
        login(VIEW, CARE, MANAGE, OPERATIONS);
        mvc.perform(get(OPS_PATH).param("days", "30")).andExpect(jsonPath("$.code").value(200))
            .andExpect(header().string("Cache-Control", "no-store"));
        verify(operations).report(argThat(w -> w.getDays() == 30));
    }

    @Test
    void invalidRangesAndDatabaseFailuresReturnSafeMessages() throws Exception
    {
        login(VIEW, CARE, MANAGE, OPERATIONS);
        for (String path : new String[] { HEALTH_PATH, OPS_PATH })
        {
            mvc.perform(get(path).param("days", "365")).andExpect(jsonPath("$.msg").value("请选择最近 7 天或最近 30 天。"));
            mvc.perform(get(path).param("days", "错误")).andExpect(jsonPath("$.code").value(500));
        }
        verifyNoInteractions(health, operations);
        when(operations.report(any())).thenThrow(new IllegalStateException("内部报错"));
        mvc.perform(get(OPS_PATH)).andExpect(jsonPath("$.msg").value("统计服务暂时不可用，请稍后重试。若问题持续，请联系管理员。"));
    }
}
