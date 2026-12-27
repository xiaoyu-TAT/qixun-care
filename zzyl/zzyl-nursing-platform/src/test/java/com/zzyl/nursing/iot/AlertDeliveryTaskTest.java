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
        var response = mock(AlertResponseService.class);
        var escalated = new AlertNotice();
        when(response.due(any())).thenReturn(List.of(8L, 9L));
        when(response.escalate(eq(8L), any())).thenThrow(new IllegalStateException());
        when(response.escalate(eq(9L), any())).thenReturn(escalated);
        var duty = mock(AlertDutyService.class);
        when(duty.due(any())).thenReturn(List.of(10L, 11L));
        doThrow(new IllegalStateException()).when(duty).follow(eq(10L), any());
        new AlertDeliveryTask(mapper, service, socket, response, duty).dispatch();
        verify(duty).follow(eq(11L), any());
        verify(socket).retry(escalated);
        verify(socket).retry(due);
        verifyNoMoreInteractions(socket);
    }
}
