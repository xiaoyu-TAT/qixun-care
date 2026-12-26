package com.zzyl.nursing.iot;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.iot.mapper.DeviceDataMapper;
import com.zzyl.nursing.iot.mapper.DeviceMapper;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import javax.jms.BytesMessage;
import javax.jms.JMSException;
import javax.jms.TextMessage;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ReportTest
{
    private final PropertyReportParser parser = new PropertyReportParser(new ObjectMapper());
    private final DeviceMapper devices = mock(DeviceMapper.class);
    private final DeviceDataMapper data = mock(DeviceDataMapper.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final ReportService reports = new ReportService(devices, data, events);
    private final String message = "{\"resource\":\"device.property\",\"event\":\"report\","
        + "\"notify_data\":{\"header\":{\"device_id\":\"p_test\",\"product_id\":\"p\"},"
        + "\"body\":{\"services\":[{\"service_id\":\"smoke\",\"event_time\":\"20260301T173045Z\","
        + "\"properties\":{\"temperature\":22,\"alarm\":false,\"none\":null}},"
        + "{\"service_id\":\"other\",\"event_time\":\"2026-03-01T17:30:46Z\",\"properties\":{\"battery\":70}}]}}}";

    @Test
    void parsesAllServicesAndConvertsUtcToShanghai()
    {
        DeviceReport report = parser.parse(message).orElseThrow();
        assertEquals("p_test", report.getIotId());
        assertEquals("p", report.getProductKey());
        List<PropertyReading> values = report.getValues();
        assertEquals(3, values.size());
        assertEquals(LocalDateTime.of(2026, 3, 2, 1, 30, 45), values.get(0).getEventTime());
        assertEquals("false", values.get(1).getValue());
        assertEquals("other", values.get(2).getServiceId());
    }

    @Test
    void ignoresMalformedEventsButKeepsOtherValidServices()
    {
        assertTrue(parser.parse("bad").isEmpty());
        assertTrue(parser.parse("{}").isEmpty());
        assertTrue(parser.parse(message.replace("device.property", "device.status")).isEmpty());
        assertEquals(1, parser.parse(message.replace("20260301T173045Z", "bad")).orElseThrow().getValues().size());
        assertTrue(parser.parse(message.replace("notify_data", "notifyData").replace("device_id", "deviceId")
            .replace("service_id", "serviceId").replace("event_time", "eventTime")).isPresent());
    }

    @Test
    void ignoresUnboundForeignAndPreviousOccupantReports()
    {
        Device device = new Device();
        device.setProductKey("other");
        when(devices.lockByIotId("p_test")).thenReturn(null, device);
        DeviceReport report = parser.parse(message).orElseThrow();
        reports.accept(report);
        reports.accept(report);
        device.setProductKey("p");
        device.setBindingTime(LocalDateTime.of(2026, 3, 3, 0, 0));
        reports.accept(report);
        verifyNoInteractions(data, events);
    }

    @Test
    void persistsOneBatchWithCurrentBindingAndPublishesOnlyAfterSuccessfulWrite()
    {
        Device device = new Device();
        device.setProductKey("p");
        device.setBindingTime(LocalDateTime.of(2026, 3, 2, 1, 30, 46));
        when(devices.lockByIotId("p_test")).thenReturn(device);
        reports.accept(parser.parse(message).orElseThrow());
        verify(data).insertBatch(eq(device), argThat(batch -> batch.size() == 1 && batch.get(0).getValue().equals("70")));
        verify(events).publishEvent(any(ReportStored.class));
    }

    @Test
    void acknowledgesBytesOnlyAfterTransactionAndLeavesFailedDeliveryForRetry() throws JMSException
    {
        ReportService service = mock(ReportService.class);
        IotAmqpConsumer consumer = new IotAmqpConsumer(mock(IotSettings.class), parser, service,
            mock(ThreadPoolTaskExecutor.class));
        BytesMessage bytes = mock(BytesMessage.class);
        when(bytes.getBody(byte[].class)).thenReturn(message.getBytes(StandardCharsets.UTF_8));
        consumer.process(bytes);
        org.mockito.InOrder order = inOrder(service, bytes);
        order.verify(service).accept(any());
        order.verify(bytes).acknowledge();

        TextMessage text = mock(TextMessage.class);
        when(text.getText()).thenReturn(message);
        doThrow(new IllegalStateException()).when(service).accept(any());
        assertThrows(IllegalStateException.class, () -> consumer.process(text));
        verify(text, never()).acknowledge();
    }

    @Test
    void rejectsReversedRange()
    {
        DataQuery query = new DataQuery();
        query.setStartTime(LocalDateTime.of(2026, 3, 1, 3, 0));
        query.setEndTime(query.getStartTime().minusMinutes(1));
        assertThrows(ServiceException.class, query::checkRange);
    }

    @Test
    void offlineHistoryIgnoresLiveReportsWithoutHidingSimilarDevices()
    {
        Device watch = new Device();
        watch.setIotId("qx.demo.v1.band15");
        watch.setProductKey("qx-demo-band");
        watch.setBindingTime(LocalDateTime.of(2026, 3, 2, 1, 30));
        when(devices.lockByIotId(anyString())).thenReturn(watch);
        List<PropertyReading> values = List.of(new PropertyReading("watch_services", "HeartRate", "68",
            watch.getBindingTime().plusMinutes(5)));
        reports.accept(new DeviceReport(watch.getIotId(), watch.getProductKey(), values));
        verifyNoInteractions(data, events);

        watch.setIotId("qx.demo.v1.band15B");
        reports.accept(new DeviceReport(watch.getIotId(), watch.getProductKey(), values));
        verify(data).insertBatch(watch, values);
        verify(events).publishEvent(any(ReportStored.class));
    }
}
