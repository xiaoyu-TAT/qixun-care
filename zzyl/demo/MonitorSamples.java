import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.SplittableRandom;

/** 与新版后端约定的离线演示手表，不注册云设备。 */
final class MonitorSamples {
    private static final String PRODUCT = "qx-demo-band";
    private static final String TYPE = "模拟智能手表";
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
            "HeartRate", "心率", "-1", "全部演示腕带", 0, ">", 100, 1, "00:00:00~23:59:59", 15, 0,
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
            // 部分手表保留两个整天的缺测，让趋势页可以核对断线和样本数。
            if (n % 3 == 2 && (day == 3 || day == 14)) continue;
            var random = new SplittableRandom(1307L * n + 71L * day);
            var date = data.now.minusDays(day).toLocalDate();
            for (int hour : new int[]{7, 13, 19}) {
                var at = date.atTime(hour, random.nextInt(60), random.nextInt(60));
                if (at.isAfter(data.now.minusMinutes(40))) continue;
                boolean closed = hour == 13 && (day == 5 + n % 5 || day == 16 + n % 12);
                observe(stay, id, iot, name, n, at, closed ? 1 : -1, random);
            }
            if (day == 0) {
                var at = data.now.minusMinutes(n < 6 ? 18 : 2 + n % 4).minusSeconds(random.nextInt(50));
                observe(stay, id, iot, name, n, at, n >= 6 ? -1 : (n % 2 == 0 ? 0 : 2), random);
            }
        }
    }

    private void observe(Samples.Stay stay, long id, String iot, String name, int n, LocalDateTime at,
                         int alarmState, SplittableRandom random) throws SQLException {
        int base = 63 + n % 8 + (at.getHour() == 13 ? 5 : 0);
        int pulse = alarmState >= 0 ? random.nextInt(103, 110) : base + random.nextInt(14);
        reading(stay, id, iot, name, "HeartRate", Integer.toString(pulse), at);
        reading(stay, id, iot, name, "xueyang", Integer.toString(random.nextInt(95, 100)), at.minusSeconds(random.nextInt(12, 56)));
        reading(stay, id, iot, name, "BodyTemp", String.format(Locale.ROOT, "%.1f", random.nextInt(361, 369) / 10.0),
            at.minusMinutes(1 + n % 3));
        if (alarmState >= 0) alert(stay, id, iot, name, at, pulse, alarmState, random.nextInt(1000));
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
        // 历史样例不生成跟进或交班，不依赖新列的默认值。
        Long claimant = claimed == null ? null : user;
        long event = data.add("alert_data", "alert_rule_id,revision,alert_rule_name,period_at,alarm_time,device_id,"
            + "binding_version,iot_id,device_name,product_key,product_name,function_id,function_name,access_location,"
            + "location_type,physical_location_type,device_description,elder_id,data_value,alert_reason,type,status,"
            + "claimed_by,claimed_at,processing_result,processor_id,processor_name,processing_time,create_time,"
            + "owner_id,handover_to,duty_version,follow_due_at,followed_at",
            rule, 1, RULE, at.withSecond(0), at, id, 1, iot, name, PRODUCT, TYPE, "HeartRate", "心率",
            stay.name(), 0, -1, Long.toString(stay.elder()), stay.elder(), Integer.toString(pulse),
            "演示腕带读数超过样例阈值，请复核。", 0, state, claimant, claimed,
            closed ? "已现场核对并登记演示结果。" : null, closed ? user : null,
            closed ? Samples.STAFF[index] + "（演）" : null, closed ? claimed.plusMinutes(2 + seed % 7) : null, created,
            claimant, null, 0, null, null);
        data.add("alert_response", "alert_id,deadline_at", event, created.plusMinutes(5));
        data.add("alert_recipient", "alert_id,user_id", event, user);
        // 仅在显式选择时让开发库管理员查询已完成历史，不入投递队列。
        if (closed && data.adminHistory) data.add("alert_recipient", "alert_id,user_id", event, 1L);
    }
}
