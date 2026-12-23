package com.zzyl.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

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
import com.zzyl.common.constant.UserConstants;
import com.zzyl.common.core.domain.entity.SysRole;
import com.zzyl.common.core.domain.entity.SysUser;
import com.zzyl.common.core.domain.model.LoginUser;
import com.zzyl.framework.web.service.PermissionService;
import com.zzyl.framework.web.service.SysPermissionService;
import com.zzyl.nursing.controller.RoomTypeController;
import com.zzyl.nursing.service.FacilityService;
import com.zzyl.system.service.ISysMenuService;
import com.zzyl.system.service.ISysRoleService;

@SpringJUnitWebConfig(AdminPermissionTest.Config.class)
class AdminPermissionTest
{
    @TestConfiguration
    @EnableMethodSecurity
    @Import({ SysPermissionService.class, PermissionService.class, RoomTypeController.class })
    @MockBean(ISysRoleService.class)
    static class Config {}

    @Autowired
    private SysPermissionService permissions;
    @Autowired
    private RoomTypeController roomTypes;
    @MockBean
    private ISysMenuService menus;
    @MockBean
    private FacilityService facilities;

    @AfterEach
    void clearLogin()
    {
        SecurityContextHolder.clearContext();
    }

    @Test
    void disabledRoleCannotGrantDeleteToViewer()
    {
        SysRole viewer = new SysRole(2L);
        viewer.setStatus(UserConstants.ROLE_NORMAL);
        SysRole disabled = new SysRole(3L);
        disabled.setStatus(UserConstants.ROLE_DISABLE);
        SysUser user = new SysUser(7L);
        user.setRoles(List.of(viewer, disabled));
        when(menus.selectMenuPermsByRoleId(2L)).thenReturn(Set.of("elder:roomType:query"));
        when(menus.selectMenuPermsByRoleId(3L)).thenReturn(Set.of("elder:roomType:remove"));

        login(user);
        roomTypes.detail(8L);
        assertThrows(AccessDeniedException.class, () -> roomTypes.remove(8L));
        verify(menus, never()).selectMenuPermsByRoleId(3L);
        verify(facilities).type(8L);
        verify(facilities, never()).deleteType(8L);
    }

    @Test
    void userMenuFallbackGrantsOnlyTheAssignedAction()
    {
        when(menus.selectMenuPermsByUserId(9L)).thenReturn(Set.of("elder:roomType:remove"));
        login(new SysUser(9L));
        assertThrows(AccessDeniedException.class, () -> roomTypes.detail(8L));
        roomTypes.remove(8L);
        verify(facilities).deleteType(8L);
    }

    @Test
    void administratorCanDeleteWithoutMenuAssignments()
    {
        SysUser admin = new SysUser(1L);
        assertEquals(Set.of("admin"), permissions.getRolePermission(admin));
        login(admin);
        roomTypes.remove(8L);
        verify(facilities).deleteType(8L);
        verifyNoInteractions(menus);
    }

    private void login(SysUser user)
    {
        LoginUser principal = new LoginUser(user, permissions.getMenuPermission(user));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }
}
