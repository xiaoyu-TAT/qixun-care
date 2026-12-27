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
import org.mybatis.spring.SqlSessionTemplate;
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
    @Autowired private SqlSessionTemplate sql;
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

    @Test
    void contractRevisionTracksRenewalAcrossPagesAndEqualSizeBindingChanges() throws Exception
    {
        String owner = login("a");
        bindPhone(owner, "a", "00000000001");
        long member = db.queryForObject("select id from family_member where open_id=?", Long.class, suffix + "a");
        long room = room(102);
        LocalDate today = LocalDate.now(IotTime.ZONE);
        // 同一签约时间按合同 ID 倒序。另留一份同手机号、同尾号但未绑定的合同。
        long replacement = stay(room, suffix + "-other-1001", "ALT-" + suffix, today);
        long[] stays = new long[101];
        for (int i = 0; i < stays.length; i++)
        {
            String number = suffix + "-" + (1000 + i);
            stays[i] = stay(room, number, "TEST-" + number, today);
            db.update("insert into family_watch_link (member_id,check_in_id,remark) values (?,?,'家属')",
                member, stays[i]);
        }

        JsonNode first = contractPage(owner, 1);
        JsonNode last = contractPage(owner, 2);
        assertEquals(first.get("revision"), last.get("revision"));
        assertEquals(first.get("revision"), request(get(CONTRACTS), owner, 200).at("/data/revision"));
        assertEquals("****1000", last.at("/records/0/contractNo").asText());
        for (int i = 0; i < 100; i++)
        {
            assertEquals("****" + (1100 - i), first.get("records").get(i).get("contractNo").asText());
        }

        // 末条续签后排到最前，直接拼接旧首页和新尾页会重复 1001 并漏掉 1000。
        assertEquals(1, db.update("update contract set sign_date=now() where check_in_id=?", stays[0]));
        JsonNode changed = contractPage(owner, 2);
        assertNotEquals(first.get("revision"), changed.get("revision"));
        assertEquals(first.at("/records/99"), changed.at("/records/0"));
        JsonNode refreshed = contractPage(owner, 1);
        assertEquals(changed.get("revision"), refreshed.get("revision"));
        assertEquals("****1000", refreshed.at("/records/0/contractNo").asText());
        for (int i = 1; i < 100; i++)
        {
            assertEquals(first.get("records").get(i - 1), refreshed.get("records").get(i));
        }
        assertEquals(changed, contractPage(owner, 2));

        // 替换尾页绑定，六个展示字段完全相同，合同身份仍已变化。
        assertEquals(1, db.update("update family_watch_link set check_in_id=? where member_id=? and check_in_id=?",
            replacement, member, stays[1]));
        JsonNode swapped = contractPage(owner, 1);
        assertEquals(refreshed.get("records"), swapped.get("records"));
        assertNotEquals(refreshed.get("revision"), swapped.get("revision"));
        JsonNode swappedLast = contractPage(owner, 2);
        assertEquals(swapped.get("revision"), swappedLast.get("revision"));
        assertEquals(changed.get("records"), swappedLast.get("records"));

        // 原合同已不在授权范围，其续签不应影响可见列表及版本。
        assertEquals(1, db.update("update contract set sign_date=now() where check_in_id=?", stays[1]));
        assertEquals(swapped, contractPage(owner, 1));
    }

    private JsonNode contractPage(String owner, int page) throws Exception
    {
        // MockMvc 多次请求共用回滚事务，绕过上次查询的 MyBatis 一级缓存。
        sql.clearCache();
        JsonNode data = request(get("/member/contract/list?pageNum=" + page + "&pageSize=100"), owner, 200).path("data");
        assertEquals(4, data.size());
        assertTrue(data.path("revision").isTextual());
        assertFalse(data.get("revision").asText().isBlank());
        assertEquals(101, data.path("total").asInt());
        assertEquals(2, data.path("pages").asInt());
        assertEquals(page == 1 ? 100 : 1, data.path("records").size());
        for (JsonNode row : data.get("records"))
        {
            assertEquals(6, row.size());
        }
        return data;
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

    private long room(int beds)
    {
        long type = insert("insert into room_type (name,bed_count,price) values (?,?,1)", suffix, beds);
        long floor = insert("insert into floor (name) values (?)", suffix);
        return insert("insert into room (floor_id,room_type_id,code) values (?,?,?)", floor, type, suffix);
    }

    private long stay(long room, String number, String idCard, LocalDate today)
    {
        long bed = insert("insert into bed (room_id,bed_number,bed_status) values (?,?,1)", room, number);
        long elder = insert("insert into elder (name,id_card_no,sex,birthday,bed_id) values ('模拟老人',?,1,'1950-01-01',?)", idCard, bed);
        long stay = insert("insert into check_in (elder_name,elder_id,id_card_no,start_date,end_date,nursing_level_name,"
            + "bed_id,bed_number,create_time) values ('模拟老人',?,?,curdate()-interval 2 day,curdate()+interval 2 day,"
            + "'模拟',?,?,curdate()-interval 2 day)",
            elder, idCard, bed, number);
        db.update("insert into contract (check_in_id,elder_id,elder_name,contract_name,contract_number,agreement_path,"
            + "third_party_name,third_party_phone,sign_date,start_date,end_date,status) values (?,?,'模拟老人','测试',?,"
            + "'test.pdf','家属','00000000001',?,?,?,1)", stay, elder, number,
            today.minusDays(1), today.minusDays(2), today.plusDays(2));
        return stay;
    }

    private long fixture()
    {
        long stay = stay(room(1), suffix, card, LocalDate.now(IotTime.ZONE));
        long elder = db.queryForObject("select elder_id from check_in where id=?", Long.class, stay);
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
