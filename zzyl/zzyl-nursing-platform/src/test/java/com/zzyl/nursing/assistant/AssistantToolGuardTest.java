package com.zzyl.nursing.assistant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.zzyl.common.exception.ServiceException;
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

    private void denied(String token, String subject, int permission)
    {
        ServiceException error = assertThrows(ServiceException.class,
            () -> guard.check(token, subject, permission));
        assertEquals(403, error.getCode());
    }
}
