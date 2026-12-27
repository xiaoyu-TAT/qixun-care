package com.zzyl.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zzyl.nursing.iot.IotTime;
import com.zzyl.nursing.iot.Device;
import com.zzyl.nursing.iot.mapper.DeviceMapper;
import com.zzyl.nursing.wechat.WechatService;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** 显式运行，使用本机 MySQL 和 Redis。模拟微信响应，合成业务数据在同一事务中回滚。 */
@SpringBootTest(properties = {"spring.config.import=optional:file:../.env[.properties]",
        "ZZYL_IOT_AMQP_ENABLED=false", "spring.quartz.auto-startup=false",
        "spring.datasource.druid.webStatFilter.enabled=false"})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Transactional
class MemberWatchIT
{
    private static final String API = "/member/user/";
    private static final String CONTRACTS = "/member/contract/list?pageNum=1&pageSize=1";
    private final String suffix = UUID.randomUUID().toString().substring(0, 8);
    private final String watch = "test_" + suffix;
    private final String card = "SYNTHETIC-" + suffix;
    @Autowired private MockMvc mvc;
    @Autowired private JdbcTemplate db;
    @Autowired private DeviceMapper devices;
    @Autowired private ObjectMapper json;
    @MockBean private WechatService wechat;

    @Test
    void watchDataRequiresVerifiedContactAndCurrentBinding() throws Exception
    {
        long device = fixture();
        String owner = login("a");
        String other = login("b");
        String form = json.writeValueAsString(Map.of("name", "模拟老人", "idCard", card, "remark", "家属"));
        assertFalse(request(get(API + "phone"), owner, 200).path("data").asBoolean());
        assertTrue(request(get(API + "my"), owner, 200).path("data").isEmpty());
        assertTrue(request(post(API + "add").content(form), owner, 500).path("msg").asText().contains("请先绑定"));
        request(get(API + "queryServiceProperties/" + watch), owner, 403);
        bindPhone(owner, "a", "00000000001");
        bindPhone(other, "b", "00000000002");
        assertEquals(0, request(get(CONTRACTS), owner, 200).at("/data/total").asInt(-1));
        request(post(API + "add").content(form), other, 500);
        request(post(API + "add").content(form), owner, 200);
        request(post(API + "add").content(form), owner, 500);
        JsonNode contracts = request(get(CONTRACTS), owner, 200).path("data");
        assertEquals(1, contracts.path("total").asInt());
        assertEquals(1, contracts.path("pages").asInt());
        assertEquals(6, contracts.at("/records/0").size());
        assertEquals("****" + suffix.substring(4), contracts.at("/records/0/contractNo").asText());
        assertEquals(0, request(get(CONTRACTS), other, 200).at("/data/total").asInt(-1));
        JsonNode family = request(get(API + "list-by-page?pageNum=1&pageSize=1"), owner, 200);
        assertEquals(1, family.path("total").asInt());
        assertEquals(watch, family.at("/data/0/iotId").asText());
        assertFalse(family.at("/data/0").has("idCard"));
        JsonNode chooser = request(get(API + "my"), owner, 200).at("/data/0");
        assertEquals("模拟老人", chooser.path("elderName").asText());
        assertEquals(family.at("/data/0/mid"), chooser.path("id"));
        assertFalse(chooser.has("iotId"));
        assertEquals("模拟老人", chooser.at("/elderVo/name").asText());
        assertEquals(family.at("/data/0/elderId"), chooser.at("/elderVo/elderId"));
        long link = family.at("/data/0/mid").asLong();
        String properties = API + "queryServiceProperties/" + watch;
        request(get(properties), other, 403);
        JsonNode reading = request(get(properties), owner, 200).at("/data/0");
        assertEquals("76", reading.path("value").asText());
        assertTrue(reading.path("eventTime").asText().contains("09:01"));

        long day = LocalDate.now(IotTime.ZONE).minusDays(1).atStartOfDay(IotTime.ZONE).toInstant().toEpochMilli();
        String query = "?iotId=" + watch + "&functionId=HeartRate&endTime=" + (day + 86399999L) + "&startTime=";
        JsonNode hours = request(get(API + "queryDeviceDataListByDay" + query + day), owner, 200).path("data");
        assertEquals(24, hours.size());
        assertEquals(74D, hours.get(9).get("dataValue").asDouble());
        assertTrue(hours.get(0).get("dataValue").isNull());
        JsonNode week = request(get(API + "queryDeviceDataListByWeek" + query + (day - 6 * 86400000L)), owner, 200);
        assertEquals(74D, week.at("/data/6/dataValue").asDouble());
        request(get(API + "pageQueryAlertData" + query + day), other, 403);
        JsonNode alerts = request(get(API + "pageQueryAlertData" + query + day), owner, 200).path("data");
        assertEquals(1, alerts.path("total").asInt());
        assertEquals("76", alerts.at("/records/0/dataValue").asText());
        assertEquals("模拟老人异常", alerts.at("/records/0/alertReason").asText());
        assertFalse(alerts.at("/records/0").has("processingResult"));
        // 使用和业务相同的映射器写入，测试事务中的 MyBatis 一级缓存会随写入失效。
        Device changed = devices.lockById(device);
        changed.setRebound(true);
        devices.update(changed);
        assertEquals(2, devices.find(watch).getBindingVersion());
        assertTrue(request(get(properties), owner, 200).path("data").isEmpty());
        assertTrue(request(get(API + "pageQueryAlertData" + query + day), owner, 200).at("/data/records").isEmpty());
        request(delete(API + "deleteById?id=" + link), other, 500);
        request(delete(API + "deleteById?id=" + link), owner, 200);
        assertEquals(0, request(get(CONTRACTS), owner, 200).at("/data/total").asInt(-1));
        request(get(properties), owner, 403);
    }

    private JsonNode request(MockHttpServletRequestBuilder request, String token, int code) throws Exception
    {
        byte[] bytes = mvc.perform(request.header("Authorization", token).contentType(MediaType.APPLICATION_JSON))
            .andReturn().getResponse().getContentAsByteArray();
        JsonNode body = json.readTree(bytes);
        assertEquals(code, body.path("code").asInt());
        return body;
    }

    private String login(String key) throws Exception
    {
        when(wechat.getOpenId(key)).thenReturn(suffix + key);
        String input = json.writeValueAsString(Map.of("code", key));
        return request(post(API + "login").content(input), "", 200).at("/data/token").asText();
    }

    private void bindPhone(String token, String key, String phone) throws Exception
    {
        String phoneCode = "phone-" + key;
        when(wechat.getPhone(phoneCode, suffix + key)).thenReturn(phone);
        String input = json.writeValueAsString(Map.of("phoneCode", phoneCode));
        assertTrue(request(post(API + "phone").content(input), token, 200).path("data").asBoolean());
        assertTrue(request(get(API + "phone"), token, 200).path("data").asBoolean());
    }

    private long fixture()
    {
        long type = insert("insert into room_type (name,bed_count,price) values (?,1,1)", suffix);
        long floor = insert("insert into floor (name) values (?)", suffix);
        long room = insert("insert into room (floor_id,room_type_id,code) values (?,?,?)", floor, type, suffix);
        long bed = insert("insert into bed (room_id,bed_number,bed_status) values (?,?,1)", room, suffix);
        long elder = insert("insert into elder (name,id_card_no,sex,birthday,bed_id) values ('模拟老人',?,1,'1950-01-01',?)", card, bed);
        long stay = insert("insert into check_in (elder_name,elder_id,id_card_no,start_date,end_date,nursing_level_name,"
            + "bed_id,bed_number,create_time) values ('模拟老人',?,?,curdate()-interval 2 day,curdate()+interval 2 day,"
            + "'模拟',?,?,curdate()-interval 2 day)",
            elder, card, bed, suffix);
        insert("insert into contract (check_in_id,elder_id,elder_name,contract_name,contract_number,agreement_path,"
            + "third_party_name,third_party_phone,sign_date,start_date,end_date,status) values (?,?,'模拟老人','测试',?,"
            + "'test.pdf','家属','00000000001',now(),curdate()-interval 2 day,curdate()+interval 2 day,1)", stay, elder, suffix);
        long device = insert("insert into device (iot_id,node_id,device_name,product_key,product_name,location_type,"
            + "physical_location_type,binding_location,device_description,remark,create_by,binding_time)"
            + " values (?,?,?,'demo','模拟手表',0,-1,?,'test','test','demo',curdate()-interval 2 day)", watch, suffix, suffix, elder);
        for (int i = 0; i < 2; i++)
        {
            db.update("insert into device_data (device_id,binding_version,iot_id,device_name,product_key,product_name,"
                + "service_id,function_id,access_location,location_type,physical_location_type,binding_location,"
                + "device_description,data_value,alarm_time) values (?,1,?,?,'demo','模拟手表','watch_services','HeartRate',"
                + "'test',0,-1,?,'test',?,curdate()-interval 1 day+interval 9 hour+interval ? minute)",
                device, watch, suffix, elder, 72 + i * 4, i);
        }
        // 同一块手表的设备故障和处理意见都不能出现在家属的健康异常列表。
        db.update("insert into alert_data (alert_rule_id,revision,alert_rule_name,period_at,alarm_time,device_id,"
            + "binding_version,iot_id,device_name,product_key,product_name,function_id,function_name,access_location,"
            + "location_type,physical_location_type,device_description,elder_id,data_value,alert_reason,type,processing_result)"
            + " select 1,1,'模拟规则',alarm_time,alarm_time,device_id,binding_version,iot_id,device_name,product_key,"
            + "product_name,function_id,'心率',access_location,location_type,physical_location_type,device_description,"
            + "binding_location,data_value,'模拟老人异常',if(data_value='76',0,1),'内部记录' from device_data where device_id=?",
            device);
        return device;
    }

    private long insert(String sql, Object... values)
    {
        db.update(sql, values);
        return db.queryForObject("select last_insert_id()", Long.class);
    }
}
