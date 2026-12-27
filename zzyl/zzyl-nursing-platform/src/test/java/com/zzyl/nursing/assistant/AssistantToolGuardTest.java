package com.zzyl.nursing.assistant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.zzyl.common.core.domain.model.LoginUser;
import com.zzyl.common.exception.ServiceException;
import java.util.Set;
import com.zzyl.nursing.assistant.mapper.AssistantAccessMapper;
import org.junit.jupiter.api.Test;

class AssistantToolGuardTest
{
    private final DifyProperties properties = new DifyProperties();
    private final AssistantAccessMapper access = mock(AssistantAccessMapper.class);
    private final AssistantToolGuard guard = new AssistantToolGuard(properties, access);

    @Test
    void rejectsMissingOrWrongCredentialsAndInvalidScopeBeforeQuery()
    {
        denied("", "qx-1-7", 4);
        properties.setWorkflowToken("unit-test");
        denied(null, "qx-1-7", 4);
        denied("other", "qx-1-7", 4);
        denied("unit-test", null, 4);
        denied("unit-test", "123", 4);
        denied("unit-test", "qx-27-3", 4);
        denied("unit-test", "qx-27-7", 3);
        denied("unit-test", "qx-9999999999999999999-7", 1);
        verifyNoInteractions(access);
    }

    @Test
    void requiresLivePermissionsEvenForAnExistingConversation()
    {
        properties.setWorkflowToken("unit-test");
        when(access.allowed(27L, "nursing:assistant:health")).thenReturn(true, false);
        guard.check("unit-test", "qx-27-4", 4);
        denied("unit-test", "qx-27-4", 4);
        denied("unit-test", "qx-27-7", 2);
        denied("unit-test", "qx-1-7", 4);
    }

    @Test
    void newToolsRequireTheirOwnScopeAndLiveBusinessPermission()
    {
        properties.setWorkflowToken("unit-test");
        denied("unit-test", "qx-27-7", 8);
        denied("unit-test", "qx-27-128", 16);
        denied("unit-test", "qx-27-032", 32);
        verifyNoInteractions(access);
        when(access.allowed(27L, "nursing:assistant:alerts")).thenReturn(true);
        when(access.allowed(27L, "nursing:alertData:list")).thenReturn(true, false);
        guard.check("unit-test", "qx-27-16", 16);
        denied("unit-test", "qx-27-16", 16);
        denied("unit-test", "qx-27-16", 32);
        denied("unit-test", "qx-27-24", 8);
    }

    @Test
    void directLookupCannotSkipChatPermissionOrUseAnUnknownAction()
    {
        var staff = new LoginUser();
        staff.setUserId(27L);
        staff.setPermissions(Set.of("nursing:assistant:basic"));
        when(access.allowed(27L, "nursing:assistant:basic")).thenReturn(true);
        assertThrows(ServiceException.class, () -> guard.signedIn(staff, "basic"));
        staff.setPermissions(Set.of("nursing:assistant:chat", "nursing:assistant:basic"));
        assertThrows(ServiceException.class, () -> guard.signedIn(staff, "remove"));
        verifyNoInteractions(access);
    }

    private void denied(String token, String subject, int permission)
    {
        ServiceException error = assertThrows(ServiceException.class,
            () -> guard.check(token, subject, permission));
        assertEquals(403, error.getCode());
    }
}
