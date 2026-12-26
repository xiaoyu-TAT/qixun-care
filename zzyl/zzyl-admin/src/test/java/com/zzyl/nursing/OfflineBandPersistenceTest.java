package com.zzyl.nursing;

import com.zzyl.nursing.iot.*;
import com.zzyl.nursing.iot.mapper.DeviceDataMapper;
import com.zzyl.nursing.iot.mapper.DeviceMapper;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OfflineBandPersistenceTest
{
    private final SingleConnectionDataSource source = new SingleConnectionDataSource(
        "jdbc:h2:mem:;MODE=MySQL", true);
    private final JdbcTemplate db = new JdbcTemplate(source);
    private final LocalDateTime at = LocalDateTime.of(2026, 3, 2, 10, 30);

    @AfterEach
    void closeDatabase()
    {
        source.destroy();
    }

    private void report(int version, String service, String field, String value, int seconds)
    {
        db.update("insert into device_data (device_id,binding_version,iot_id,service_id,function_id,data_value,alarm_time)"
            + " values (12,?,'qx.demo.v1.band3',?,?,?,?)", version, service, field, value, at.plusSeconds(seconds));
    }

    @Test
    void latestReadingsAndHistoryUseTheLocalBindingAndEachMetricsReportTime() throws Exception
    {
        db.execute("create table device(id bigint, binding_version int)");
        db.execute("create table device_data(id bigint auto_increment, device_id bigint, binding_version int, "
            + "iot_id varchar, service_id varchar, function_id varchar, data_value varchar, alarm_time timestamp)");
        db.update("insert into device values (12, 2)");
        report(2, "watch_services", "HeartRate", "73", 0);
        report(2, "watch_services", "xueyang", "98", -17);
        report(2, "watch_services", "BodyTemp", "36.5", -60);
        report(2, "watch_services", "HeartRate", "60", -120);
        report(1, "watch_services", "HeartRate", "80", 5);
        report(2, "sleep_services", "HeartRate", "90", 10);
        report(2, "watch_services", "BatteryPercentage", "89", 20);

        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(source);
        factory.setMapperLocations(new ClassPathResource("mapper/nursing/DeviceDataMapper.xml"));
        DeviceDataMapper data = new SqlSessionTemplate(factory.getObject()).getMapper(DeviceDataMapper.class);
        var cloud = mock(IotGateway.class);
        var mapper = mock(DeviceMapper.class);
        Device band = new Device();
        band.setId(12L);
        band.setIotId("qx.demo.v1.band3");
        band.setProductKey("qx-demo-band");
        band.setBindingVersion(2);
        band.setBindingTime(at.minusDays(1));
        when(mapper.find(band.getIotId())).thenReturn(band);
        var devices = new DeviceService(mapper, cloud, mock(ProductCatalog.class), data);
        Map<String, PropertyReading> latest = devices.properties(band.getIotId()).stream()
            .collect(Collectors.toMap(PropertyReading::getFunctionId, reading -> reading));
        assertEquals(3, latest.size());
        assertEquals("73", latest.get("HeartRate").getValue());
        assertEquals(at, latest.get("HeartRate").getEventTime());
        assertEquals("98", latest.get("xueyang").getValue());
        assertEquals(at.minusSeconds(17), latest.get("xueyang").getEventTime());
        assertEquals("36.5", latest.get("BodyTemp").getValue());
        assertEquals(at.minusMinutes(1), latest.get("BodyTemp").getEventTime());

        var query = new DataQuery();
        query.setDeviceId(12L);
        query.setBindingVersion(2);
        query.setIotId(band.getIotId());
        query.setServiceId("watch_services");
        query.setFunctionId("HeartRate");
        var reports = new ReportService(mapper, data, event -> fail("读取历史不应产生上报事件"));
        assertEquals(List.of("60", "73"), reports.series(query).stream()
            .map(PropertyReading::getValue).collect(Collectors.toList()));

        db.update("update device set binding_version=3");
        report(3, "watch_services", "HeartRate", "78", 60);
        assertTrue(devices.properties(band.getIotId()).isEmpty());
        band.setBindingVersion(3);
        assertEquals("78", devices.properties(band.getIotId()).get(0).getValue());
        band.setBindingTime(at.plusMinutes(2));
        assertTrue(devices.properties(band.getIotId()).isEmpty());
        verifyNoInteractions(cloud);
    }
}
