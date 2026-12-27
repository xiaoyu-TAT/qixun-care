package com.zzyl.nursing.stay;

import com.zzyl.common.core.domain.entity.SysUser;
import com.zzyl.common.core.domain.model.LoginUser;
import com.zzyl.framework.web.service.PermissionService;
import com.zzyl.nursing.controller.StayLifecycleController;
import com.zzyl.nursing.dto.AbstractStayChange;
import com.zzyl.nursing.service.StayLifecycleService;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@SpringJUnitWebConfig(StayPermissionTest.Config.class)
class StayPermissionTest
{
    @TestConfiguration
    @EnableMethodSecurity
    @Import({PermissionService.class, StayLifecycleController.class})
    static class Config {}

    @Autowired StayLifecycleController controller;
    @MockBean StayLifecycleService service;

    private static final String QUERY = "nursing:checkIn:query";
    private static final String RENEW = "nursing:checkIn:renew";
    private static final String MOVE = "nursing:checkIn:move";
    private static final String CHECKOUT = "nursing:checkIn:checkout";

    private void login(String... permissions)
    {
        SysUser staff = new SysUser(7L);
        staff.setUserName("合成员工");
        LoginUser login = new LoginUser(7L, 1L, staff, Set.of(permissions));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(login, null));
    }

    @AfterEach
    void clear()
    {
        SecurityContextHolder.clearContext();
    }

    @Test
    void queryAndEachActionHaveSeparatePermissions()
    {
        login(MOVE, CHECKOUT, RENEW);
        assertThrows(AccessDeniedException.class, () -> controller.timeline(100L));
        assertThrows(AccessDeniedException.class, () -> controller.review(100L));
        assertThrows(AccessDeniedException.class, () -> controller.move(100L, new AbstractStayChange.Move()));
        login(QUERY, RENEW);
        assertThrows(AccessDeniedException.class, () -> controller.renew(100L, new AbstractStayChange.Renew()));
        assertThrows(AccessDeniedException.class, () -> controller.checkout(100L, new AbstractStayChange.Checkout()));
        verifyNoInteractions(service);
        controller.timeline(100L);
        verify(service).timeline(100L);
        login(QUERY, CHECKOUT);
        controller.review(100L);
        verify(service).review(100L);
        login(QUERY, MOVE);
        var form = new AbstractStayChange.Move();
        controller.move(100L, form);
        verify(service).move(100L, form, "合成员工");
    }

    @Test
    void validationRequiresExplicitConfirmationAndAContractUpload() throws Exception
    {
        login(QUERY, CHECKOUT, RENEW, "nursing:checkIn:add");
        var mvc = MockMvcBuilders.standaloneSetup(controller).build();
        mvc.perform(post("/nursing/checkIn/100/checkout").contentType(MediaType.APPLICATION_JSON).accept(MediaType.APPLICATION_JSON)
            .content("{\"version\":0,\"taskVersions\":[]}"))
            .andExpect(jsonPath("$.code").value(500)).andExpect(jsonPath("$.msg").value("请核对未结事项并确认退住。"));
        mvc.perform(post("/nursing/checkIn/100/renew").contentType(MediaType.APPLICATION_JSON).accept(MediaType.APPLICATION_JSON)
            .content("{\"version\":0,\"contractName\":\"续签\",\"signDate\":\"2026-02-01 10:00:00\","
                + "\"endDate\":\"2027-02-01 10:00:00\",\"agreementPath\":\"非合同目录\"}"))
            .andExpect(jsonPath("$.code").value(500)).andExpect(jsonPath("$.msg").value("请使用合同目录中的附件。"));
        verifyNoInteractions(service);
    }
}
