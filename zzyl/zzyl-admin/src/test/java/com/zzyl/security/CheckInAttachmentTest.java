package com.zzyl.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import com.zzyl.framework.web.service.PermissionService;
import com.zzyl.oss.AttachmentStorage;
import com.zzyl.web.controller.common.CommonController;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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

    @Test
    void invoiceRequiresCheckInDetailsAndIsReadOnly() throws Exception
    {
        MockHttpServletResponse response = new MockHttpServletResponse();
        assertThrows(AccessDeniedException.class,
            () -> controller.attachment("local", "invoice", "2026", "12", IMAGE, response));
        verifyNoInteractions(storage);

        when(permissions.hasAnyPermi("nursing:checkIn:query")).thenReturn(true);
        controller.attachment("local", "invoice", "2026", "12", IMAGE, response);
        verify(storage).read("local", "invoice/2026/12/" + IMAGE, response.getOutputStream());
        assertEquals("image/png", response.getContentType());
        assertEquals("private, no-store", response.getHeader("Cache-Control"));
        assertThrows(AccessDeniedException.class, () -> controller.uploadFile(null, "invoice"));
        verifyNoMoreInteractions(storage);
    }
}
