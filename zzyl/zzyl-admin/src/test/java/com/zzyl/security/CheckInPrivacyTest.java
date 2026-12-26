package com.zzyl.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zzyl.common.core.domain.model.LoginUser;
import com.zzyl.framework.web.service.PermissionService;
import com.zzyl.nursing.controller.CheckInController;
import com.zzyl.nursing.domain.Contract;
import com.zzyl.nursing.service.ICheckInService;
import com.zzyl.nursing.vo.*;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringJUnitWebConfig(CheckInPrivacyTest.Config.class)
class CheckInPrivacyTest
{
    @TestConfiguration
    @EnableMethodSecurity
    @Import({PermissionService.class, CheckInController.class})
    static class Config {}

    @Autowired private CheckInController controller;
    @MockBean private ICheckInService service;
    private static final String DETAIL = "nursing:checkIn:query";
    private static final String REVEAL = "nursing:checkIn:sensitive";

    @AfterEach
    void clear()
    {
        SecurityContextHolder.clearContext();
    }

    private void login(String... permissions)
    {
        var login = new LoginUser();
        login.setPermissions(Set.of(permissions));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(login, null));
    }

    private CheckInDetailVo record()
    {
        var record = new CheckInDetailVo();
        var resident = new CheckInElderVo();
        resident.setName("演示长者");
        resident.setAddress("保密住址");
        resident.setPhone("00000001234");
        resident.setIdCardNo("000" + "6".repeat(11) + "9900");
        resident.setBirthday(LocalDate.of(1950, 2, 3));
        resident.setIdCardPortraitImg("保密证件正面");
        resident.setIdCardNationalEmblemImg("保密证件背面");
        var family = new ElderFamilyVo();
        family.setName("顾保密");
        family.setPhone("00000005678");
        record.setElderFamilyVoList(List.of(family));
        record.setCheckInElderVo(resident);
        var config = new CheckInConfigVo();
        config.setInvoiceImage("保密发票");
        config.setCheckInId(8L);
        record.setCheckInConfigVo(config);
        var contract = new Contract();
        contract.setAgreementPath("保密合同");
        contract.setThirdPartyName("张保密");
        contract.setThirdPartyPhone("短号码");
        record.setContract(contract);
        return record;
    }

    @Test
    void bothEntryPointsAreMaskedEvenForAnAuthorizedEmployee() throws Exception
    {
        login(DETAIL, REVEAL);
        when(service.detail(8L)).thenReturn(record());
        when(service.activeByBed(12L)).thenReturn(record());
        for (var item : List.of(controller.detail(8L).getData(), controller.byBed(12L).getData()))
        {
            var resident = item.getCheckInElderVo();
            assertEquals("演示长者", resident.getName());
            assertEquals("000***********9900", resident.getIdCardNo());
            assertEquals("000****1234", resident.getPhone());
            assertEquals("000****5678", item.getElderFamilyVoList().get(0).getPhone());
            assertEquals(8L, item.getCheckInConfigVo().getCheckInId());
            assertNull(resident.getBirthday());
            String json = new ObjectMapper().findAndRegisterModules().writeValueAsString(item);
            assertFalse(json.contains("保密"));
            assertFalse(json.contains("短号码"));
        }
    }

    @Test
    void explicitRevealRequiresBothPermissions()
    {
        login(DETAIL);
        assertThrows(AccessDeniedException.class, () -> controller.sensitive(8L));
        login(REVEAL);
        assertThrows(AccessDeniedException.class, () -> controller.sensitive(8L));
        verifyNoInteractions(service);
        login(DETAIL, REVEAL);
        when(service.detail(8L)).thenReturn(record());
        var result = controller.sensitive(8L).getData();
        assertEquals("保密住址", result.getCheckInElderVo().getAddress());
        assertEquals("保密发票", result.getCheckInConfigVo().getInvoiceImage());
    }
}
