package com.zzyl.nursing.iot;

import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.iot.mapper.DeviceMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DeviceServiceTest
{
    private final DeviceMapper mapper = mock(DeviceMapper.class);
    private final IotGateway cloud = mock(IotGateway.class);
    private final ProductCatalog catalog = mock(ProductCatalog.class);
    private final DeviceService service = new DeviceService(mapper, cloud, catalog);
    private final DeviceForm form = new DeviceForm();

    @BeforeEach
    void setup()
    {
        form.setProductKey("p1");
        form.setDeviceName("联调手表");
        form.setNodeId("watch01");
        form.setBindingLocation(9L);
        form.setLocationType(0);
        when(catalog.require("p1")).thenReturn(new Product("p1", "手表"));
        when(mapper.lockLocation(-1, 9L)).thenReturn(new Binding(9L, "模拟老人", "9", -1));
        when(cloud.register(any())).thenReturn(new Registration("p1_watch01", "one-time"));
    }

    @Test
    void derivesWearableBindingFromTheCurrentResident()
    {
        Registration registration = service.register(form, "tester");
        ArgumentCaptor<Device> stored = ArgumentCaptor.forClass(Device.class);
        verify(mapper).insert(stored.capture());
        assertEquals(-1, stored.getValue().getPhysicalLocationType());
        assertEquals("模拟老人", stored.getValue().getRemark());
        assertEquals("手表", stored.getValue().getProductName());
        assertEquals("p1_watch01", registration.getIotId());
        assertEquals("one-time", registration.getSecret());
    }

    @Test
    void rejectsMovedOutResidentsAndMissingPhysicalLocationsBeforeCloudWrites()
    {
        form.setBindingLocation(55L);
        assertThrows(ServiceException.class, () -> service.register(form, "tester"));
        form.setLocationType(1);
        assertThrows(ServiceException.class, () -> service.register(form, "tester"));
        verifyNoInteractions(cloud);
        verify(mapper, never()).insert(any());
    }

    @Test
    void rejectsDuplicateBindingsWithoutRegisteringAnotherDevice()
    {
        when(mapper.conflict(any())).thenReturn("位置");
        ServiceException e = assertThrows(ServiceException.class, () -> service.register(form, "tester"));
        assertTrue(e.getMessage().contains("绑定"));
        verifyNoInteractions(cloud);
    }

    @Test
    void existingDeviceMustBelongToTheSelectedProductAndNode()
    {
        form.setIotId("other_watch01");
        when(cloud.describe(form.getIotId())).thenReturn(new CloudDevice("other", "watch01", "OFFLINE", null));
        assertThrows(ServiceException.class, () -> service.register(form, "tester"));
        verify(cloud, never()).register(any());
        verify(mapper, never()).insert(any());
    }

    @Test
    void doesNotRemoveAnImportedCloudDevice()
    {
        Device imported = new Device();
        imported.setIotId("p1_watch01");
        imported.setManaged(false);
        when(mapper.lockByIotId("p1_watch01")).thenReturn(imported);
        service.remove("p1_watch01");
        verify(mapper).delete("p1_watch01");
        verifyNoInteractions(cloud);
    }
}
