package com.zzyl.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import com.zzyl.framework.web.service.PermissionService;
import com.zzyl.common.core.redis.RedisCache;
import com.zzyl.common.core.domain.model.LoginUser;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import com.zzyl.oss.AttachmentStorage;
import com.zzyl.web.controller.common.CommonController;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;

@ExtendWith(MockitoExtension.class)
class CheckInAttachmentTest
{
    private static final String IMAGE = "0123456789abcdef0123456789abcdef.png";

    @InjectMocks private CommonController controller;
    @Mock private PermissionService permissions;
    @Mock private AttachmentStorage storage;
    @Mock private RedisCache cache;

    @ParameterizedTest
    @CsvSource({
        "nursing-project, 'nursing:project:add,nursing:project:edit', 'nursing:project:list,nursing:project:query'",
        "room-type, 'elder:roomType:add,elder:roomType:edit', 'elder:roomType:list,elder:roomType:query'",
        "elder-photo, nursing:checkIn:add, nursing:checkIn:query"
    })
    void readPermissionsDoNotGrantUploadAccess(String category, String write, String read) throws Exception
    {
        assertThrows(AccessDeniedException.class, () -> controller.uploadFile(null, category));
        verify(permissions).hasAnyPermi(write);
        when(permissions.hasAnyPermi(write + "," + read)).thenReturn(true);
        controller.attachment("local", category, "2026", "12", IMAGE, new MockHttpServletResponse());
        verify(storage).read(eq("local"), eq(category + "/2026/12/" + IMAGE), any());
        verifyNoMoreInteractions(storage);
    }

    @Test
    void invoiceRequiresCheckInDetailsAndIsReadOnly() throws Exception
    {
        MockHttpServletResponse response = new MockHttpServletResponse();
        assertThrows(AccessDeniedException.class,
            () -> controller.attachment("local", "invoice", "2026", "12", IMAGE, response));
        verifyNoInteractions(storage);

        when(permissions.hasPermi("nursing:checkIn:query")).thenReturn(true);
        assertThrows(AccessDeniedException.class,
            () -> controller.attachment("local", "invoice", "2026", "12", IMAGE, response));
        when(permissions.hasPermi("nursing:checkIn:sensitive")).thenReturn(true);
        controller.attachment("local", "invoice", "2026", "12", IMAGE, response);
        verify(storage).read("local", "invoice/2026/12/" + IMAGE, response.getOutputStream());
        assertEquals("image/png", response.getContentType());
        assertEquals("private, no-store", response.getHeader("Cache-Control"));
        assertThrows(AccessDeniedException.class, () -> controller.uploadFile(null, "invoice"));
        verifyNoMoreInteractions(storage);
    }

    @Test
    void applicationStaffMayOnlyPreviewTheirOwnRecentUpload() throws Exception
    {
        var login = new LoginUser();
        login.setUserId(7L);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(login, null));
        try
        {
            when(permissions.hasPermi(anyString())).thenAnswer(inv -> "nursing:checkIn:add".equals(inv.getArgument(0)));
            var response = new MockHttpServletResponse();
            assertThrows(AccessDeniedException.class,
                () -> controller.attachment("local", "identity", "2026", "12", IMAGE, response));
            String owned = "checkin:preview:7:/common/attachments/local/identity/2026/12/" + IMAGE;
            when(cache.hasKey(anyString())).thenAnswer(inv -> owned.equals(inv.getArgument(0)));
            controller.attachment("local", "identity", "2026", "12", IMAGE, response);
            verify(storage).read("local", "identity/2026/12/" + IMAGE, response.getOutputStream());
            login.setUserId(9L);
            assertThrows(AccessDeniedException.class,
                () -> controller.attachment("local", "identity", "2026", "12", IMAGE, response));
            assertThrows(AccessDeniedException.class,
                () -> controller.attachment("local", "contract", "2026", "12", IMAGE, response));
            verifyNoMoreInteractions(storage);
        }
        finally
        {
            SecurityContextHolder.clearContext();
        }
    }
}
