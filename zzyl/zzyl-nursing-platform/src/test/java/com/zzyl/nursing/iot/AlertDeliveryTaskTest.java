package com.zzyl.nursing.iot;

import com.zzyl.nursing.iot.mapper.AlertDeliveryMapper;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.*;

class AlertDeliveryTaskTest
{
    @Test
    void oneBrokenReminderCannotBlockAnotherOrCauseAnExtraSend()
    {
        var mapper = mock(AlertDeliveryMapper.class);
        var service = mock(AlertDeliveryService.class);
        var socket = mock(AlertSocket.class);
        var broken = new AlertNotice();
        var handled = new AlertNotice();
        var due = new AlertNotice();
        when(mapper.due(any())).thenReturn(List.of(broken, handled, due));
        when(service.reserve(eq(broken), any())).thenThrow(new IllegalStateException());
        when(service.reserve(eq(due), any())).thenReturn(due);
        new AlertDeliveryTask(mapper, service, socket).dispatch();
        verify(socket).retry(due);
        verifyNoMoreInteractions(socket);
    }
}
