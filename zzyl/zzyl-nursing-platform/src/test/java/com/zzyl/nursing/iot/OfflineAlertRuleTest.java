package com.zzyl.nursing.iot;

import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.iot.mapper.AlertRuleMapper;
import com.zzyl.nursing.iot.mapper.DeviceMapper;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OfflineAlertRuleTest
{
    private final AlertRuleMapper rules = mock(AlertRuleMapper.class);
    private final DeviceMapper devices = mock(DeviceMapper.class);
    private final IotGateway cloud = mock(IotGateway.class);
    private final ProductCatalog catalog = mock(ProductCatalog.class);
    private final AlertRuleService service = new AlertRuleService(rules, devices, catalog, cloud);

    private AlertRule rule(String product)
    {
        AlertRule rule = new AlertRule();
        rule.setAlertRuleName("腕带读数复核");
        rule.setProductKey(product);
        rule.setAlertEffectivePeriod("00:00:00~23:59:59");
        rule.setFunctionId("HeartRate");
        rule.setValue(BigDecimal.valueOf(100));
        rule.setOperator(">");
        rule.setAlertDataType(0);
        return rule;
    }

    @Test
    void existingSampleIsProtectedEvenWhenSubmittedWithARealProduct()
    {
        AlertRule stored = rule("qx-demo-band");
        stored.setCreateBy("qx.demo.v1");
        when(rules.find(1L)).thenReturn(stored);
        assertAll(
            () -> assertThrows(ServiceException.class, () -> service.save(1L, rule("band"), "tester")),
            () -> assertThrows(ServiceException.class, () -> service.status(1L, 1, "tester")),
            () -> assertThrows(ServiceException.class, () -> service.status(1L, 0, "tester")),
            () -> assertThrows(ServiceException.class, () -> service.remove(1L))
        );
        verify(rules, never()).update(any());
        verify(rules, never()).status(anyLong(), anyInt(), anyString());
        verify(rules, never()).delete(anyLong());
        verifyNoInteractions(cloud, catalog);
    }

    @Test
    void newRulesCannotTargetSamplesOrFetchTheirProduct()
    {
        var local = new AlertRuleService(rules, devices, new ProductCatalog(cloud, null, null, null), cloud);
        assertThrows(ServiceException.class, () -> local.save(null, rule("qx-demo-band"), "tester"));
        assertThrows(ServiceException.class, () -> local.options("qx-demo-band"));

        Device band = new Device();
        band.setIotId("qx.demo.v1.band2");
        band.setProductKey("qx-demo-band");
        when(devices.find(band.getIotId())).thenReturn(band);
        AlertRule submitted = rule("other");
        submitted.setIotId(band.getIotId());
        assertThrows(ServiceException.class, () -> service.save(null, submitted, "tester"));
        verifyNoInteractions(cloud, catalog, rules);
    }

    @Test
    void realRulesStillUseTheProductModelAndPermitChanges()
    {
        AlertRule stored = rule("qx-demo-band-pro");
        stored.setCreateBy("qx.demo.v1");
        when(rules.find(2L)).thenReturn(stored);
        when(catalog.require(stored.getProductKey())).thenReturn(new Product(stored.getProductKey(), "手表"));
        when(cloud.model(stored.getProductKey())).thenReturn(List.of(Map.of("service_id", "watch_services",
            "properties", List.of(Map.of("property_name", "HeartRate", "data_type", "int", "description", "心率")))));
        when(rules.update(stored)).thenReturn(1);
        when(rules.status(2L, 1, "tester")).thenReturn(1);
        when(rules.delete(2L)).thenReturn(1);
        service.save(2L, stored, "tester");
        assertEquals("心率", stored.getFunctionName());
        service.status(2L, 1, "tester");
        service.remove(2L);
        verify(rules).update(stored);
        verify(rules).status(2L, 1, "tester");
        verify(rules).delete(2L);
    }
}
