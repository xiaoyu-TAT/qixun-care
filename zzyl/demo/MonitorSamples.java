import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.Locale;

/** 独立虚拟产品，不注册云设备，也不进入手表和睡眠带的断报巡检。 */
final class MonitorSamples {
    private static final String PRODUCT = "qx-demo-band";
    private static final String TYPE = "腕式体征仪（演）";
    private static final String RULE = "腕带读数复核（演）";
    private final Samples data;
    private long rule;

    MonitorSamples(Samples data) {
        this.data = data;
    }

    void generate() throws SQLException {
        rule = data.add("alert_rule", "alert_rule_name,product_key,product_name,module_id,module_name,function_id,"
            + "function_name,iot_id,device_name,alert_data_type,operator,value,duration,alert_effective_period,"
            + "alert_silent_period,status,create_time,create_by", RULE, PRODUCT, TYPE, "watch_services", "腕带指标",
            "HeartRate", "心率", "-1", "全部演示腕带", 0, ">", 100, 1, "00:00:00-23:59:59", 15, 0,
            data.now.minusDays(32), Samples.MARK);
        int index = 0;
        for (var stay : data.stays) {
            if (stay.active() && stay.seq() % 4 == 1) device(stay, index++);
        }
    }

    private void device(Samples.Stay stay, int n) throws SQLException {
        String iot = Samples.MARK + ".band" + n;
        String name = stay.number() + " 腕带（演）";
        LocalDateTime bound = data.now.minusDays(31);
        long id = data.add("device", "iot_id,node_id,device_name,product_key,product_name,location_type,"
            + "physical_location_type,binding_location,device_description,remark,managed,create_by,create_time,binding_time",
            iot, iot, name, PRODUCT, TYPE, 0, -1, stay.elder(), Long.toString(stay.elder()), stay.name(),
            0, Samples.MARK, bound, bound);
        for (int day = 29; day >= 0; day--) {
            var at = data.now.minusDays(day).minusMinutes(day == 0 && n < 6 ? 18 : 2 + n % 4);
            int seed = day * 19 + n * 7;
            boolean closed = day == 5 + n % 5 || day == 16 + n % 12;
            boolean open = day == 0 && n < 6;
            int pulse = closed || open ? 103 + seed % 7 : 65 + seed % 19;
            reading(stay, id, iot, name, "HeartRate", Integer.toString(pulse), at);
            reading(stay, id, iot, name, "xueyang", Integer.toString(95 + seed % 5), at.minusSeconds(17 + n));
            reading(stay, id, iot, name, "BodyTemp", String.format(Locale.ROOT, "%.1f", 36.1 + seed % 8 / 10.0),
                at.minusMinutes(1 + n % 3));
            if (closed || open) {
                alert(stay, id, iot, name, at, pulse, closed ? 1 : n % 2 == 0 ? 0 : 2, seed);
            }
        }
    }

    private void reading(Samples.Stay stay, long id, String iot, String name, String function, String value, LocalDateTime at)
            throws SQLException {
        data.add("device_data", "device_id,binding_version,iot_id,device_name,product_key,product_name,"
            + "service_id,function_id,access_location,location_type,physical_location_type,binding_location,"
            + "device_description,data_value,alarm_time,create_time", id, 1, iot, name, PRODUCT, TYPE, "watch_services",
            function, stay.name(), 0, -1, stay.elder(), Long.toString(stay.elder()), value, at, at.plusSeconds(2));
    }

    private void alert(Samples.Stay stay, long id, String iot, String name, LocalDateTime at, int pulse, int state, int seed)
            throws SQLException {
        int index = seed % data.staff.length;
        long user = data.staff[index];
        LocalDateTime created = at.plusSeconds(3);
        LocalDateTime claimed = state == 0 ? null : created.plusSeconds(35 + seed % 450);
        boolean closed = state == 1;
        long event = data.add("alert_data", "alert_rule_id,revision,alert_rule_name,period_at,alarm_time,device_id,"
            + "binding_version,iot_id,device_name,product_key,product_name,function_id,function_name,access_location,"
            + "location_type,physical_location_type,device_description,elder_id,data_value,alert_reason,type,status,"
            + "claimed_by,claimed_at,processing_result,processor_id,processor_name,processing_time,create_time",
            rule, 1, RULE, at.withSecond(0), at, id, 1, iot, name, PRODUCT, TYPE, "HeartRate", "心率",
            stay.name(), 0, -1, Long.toString(stay.elder()), stay.elder(), Integer.toString(pulse),
            "演示腕带读数超过样例阈值，请复核。", 0, state, claimed == null ? null : user, claimed,
            closed ? "已现场核对并登记演示结果。" : null, closed ? user : null,
            closed ? Samples.STAFF[index] + "（演）" : null, closed ? claimed.plusMinutes(2 + seed % 7) : null, created);
        data.add("alert_response", "alert_id,deadline_at", event, created.plusMinutes(5));
        data.add("alert_recipient", "alert_id,user_id", event, user);
        // 仅在显式选择时让开发库管理员查询已完成历史，不入投递队列。
        if (closed && data.adminHistory) data.add("alert_recipient", "alert_id,user_id", event, 1L);
    }
}
