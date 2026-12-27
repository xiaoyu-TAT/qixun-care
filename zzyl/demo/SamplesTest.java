import java.time.LocalDateTime;
import java.util.*;

/** 只在内存中录制写入行为，不启动服务、不访问用户数据。 */
public class SamplesTest {
    static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 27, 14, 15);
    static final Map<String, List<Map<String, Object>>> rows = new HashMap<>();

    static long record(String table, String columns, Object[] values) {
        String[] names = columns.split(",");
        assert names.length == values.length : table;
        Map<String, Object> row = new HashMap<>();
        for (int i = 0; i < names.length; i++) {
            assert !row.containsKey(names[i]) : names[i];
            row.put(names[i], values[i]);
        }
        List<Map<String, Object>> entries = rows.computeIfAbsent(table, key -> new ArrayList<>());
        entries.add(row);
        return entries.size() + (table.equals("sys_user") ? 100 : 0);
    }

    static long count(String table, String field, Object value) {
        return rows.get(table).stream().filter(row -> Objects.equals(row.get(field), value)).count();
    }

    public static void main(String[] args) throws Exception {
        referenceChecks();
        for (int day = 0; day < 7; day++) {
            rows.clear();
            exercise(NOW.plusDays(day).withHour(day == 0 ? 0 : day == 1 ? 23 : 14));
        }
        System.out.println("合成样例离线检查通过");
    }

    // 与正式核查使用相同的依赖顺序和引用展开逻辑。外部记录不能进入删除清单。
    static void referenceChecks() {
        Map<String, String> ids = new HashMap<>();
        Map<String, String> conditions = new HashMap<>();
        Set<String> protectedTables = new HashSet<>();
        for (var table : Demo.TABLES) {
            String condition = table.where(ids);
            assert !condition.contains("@") && !ids.containsKey(table.name());
            conditions.put(table.name(), condition);
            ids.put(table.name(), "(" + (ids.size() + 1) + ")");
            try {
                table.requireOwned();
            } catch (IllegalStateException expected) {
                protectedTables.add(table.name());
            }
        }
        assert protectedTables.containsAll(List.of("stay_change", "alert_duty_event", "alert_delivery"));
        for (String column : List.of("from_id", "to_id", "actor_id")) {
            assert conditions.get("alert_duty_event").contains(column + " in " + ids.get("sys_user")) : column;
        }
        assert conditions.get("alert_duty_event").contains("alert_id in " + ids.get("alert_data"));
        assert conditions.get("stay_change").contains("check_in_id in " + ids.get("check_in"));
        for (String column : List.of("old_bed_id", "new_bed_id")) {
            assert conditions.get("stay_change").contains(column + " in " + ids.get("bed")) : column;
        }
        for (String column : List.of("started_by", "aborted_by")) {
            assert conditions.get("care_order").contains(column + " in " + ids.get("sys_user")) : column;
        }
        for (String column : List.of("owner_id", "handover_to")) {
            assert conditions.get("alert_data").contains(column + " in " + ids.get("sys_user")) : column;
        }
        assert conditions.get("care_order").contains("link_id in " + ids.get("family_watch_link"));
        assert conditions.get("care_bill").contains("order_id in " + ids.get("care_order"));
    }

    static void exercise(LocalDateTime now) throws Exception {
        Samples samples = new Samples(now, SamplesTest::record);
        samples.adminHistory = now.getDayOfMonth() % 2 == 0;
        samples.generate();
        assert samples.counts.get("floor") == 3 && samples.counts.get("bed") == 87;
        assert count("bed", "bed_status", 1) == 72;
        assert count("check_in", "status", 0) == 72 && count("check_in", "status", 1) == 9;
        for (String table : List.of("contract", "check_in_config", "elder", "health_assessment", "family_member", "family_watch_link")) {
            assert samples.counts.get(table) == 81 : table;
        }
        assert count("sys_user", "status", "1") == 6;
        assert !rows.containsKey("sys_user_role");
        for (Map<String, Object> staff : rows.get("sys_user")) {
            assert !staff.containsKey("password") && !staff.containsKey("phonenumber");
        }
        for (Map<String, Object> elder : rows.get("elder")) {
            assert elder.get("id_card_no").toString().matches("QXDEMO[0-9]{12}");
            assert elder.get("name").toString().endsWith("（演）");
        }
        for (Map<String, Object> family : rows.get("family_member")) {
            assert family.get("phone").toString().matches("0000000[0-9]{4}");
        }
        assert count("nursing_plan", "status", 0) == 3 && count("nursing_level", "status", 1) == 3;
        long late = rows.get("care_task").stream().filter(task -> task.get("executed_at") != null
            && ((LocalDateTime) task.get("executed_at")).isAfter((LocalDateTime) task.get("due_at"))).count();
        assert late > 0 && count("care_reminder", "kind", 2) == count("care_task", "status", 0) + late;
        assert count("care_task", "status", 0) > 0 && count("care_task", "status", 1) > 1000;
        assert count("care_task", "status", 2) > 0 && count("care_task", "assignee_id", null) > 0;
        assert count("care_transfer", "kind", 1) > 0 && count("care_reminder", "kind", 2) > 0;
        for (int shift = 0; shift < 3; shift++) assert count("care_task", "shift_no", shift) > 0;
        for (int type = 0; type < 2; type++) assert count("reservation_slot", "visit_type", type) > 0;
        for (int state = 0; state < 3; state++) {
            assert count("reservation", "status", state) > 0;
            assert count("care_order", "status", state) > 0;
        }
        Set<Object> pendingTimes = new HashSet<>();
        for (var order : rows.get("care_order")) {
            // 历史订单保留当时可核对的信息，不推测服务开始时间或会员评价。
            for (String field : List.of("started_by", "started_at", "aborted_by", "aborted_at", "abort_reason",
                    "rating", "review_note", "reviewed_at")) {
                assert order.containsKey(field) && order.get(field) == null : field;
            }
            if (order.get("status").equals(1)) {
                assert order.get("completed_by") != null && order.get("completed_at") != null;
                assert order.get("service_note") != null;
            }
            var service = (LocalDateTime) order.get("service_time");
            assert ((LocalDateTime) order.get("create_time")).isBefore(service) && service.getSecond() == 0;
            if (order.get("status").equals(0)) {
                assert service.isAfter(now);
                pendingTimes.add(service);
            }
        }
        assert pendingTimes.size() >= 8;
        assert count("reservation_slot", "enabled", 0) > 0;
        assert rows.get("reservation_slot").stream().filter(slot ->
            ((LocalDateTime) slot.get("visit_time")).toLocalDate().equals(now.toLocalDate())).count() >= 6;
        assert rows.get("reservation").stream().anyMatch(visit -> visit.get("status").equals(0)
            && ((LocalDateTime) visit.get("visit_time")).isBefore(now.minusMinutes(30)));
        int n = 0;
        for (var slot : rows.get("reservation_slot")) {
            long id = ++n;
            long occupied = rows.get("reservation").stream().filter(row -> row.get("slot_id").equals(id)
                && !row.get("status").equals(2)).count();
            assert occupied == (int) slot.get("booked") && occupied <= (int) slot.get("capacity");
        }
        assert count("care_order", "status", 1) == rows.get("care_bill").size();
        for (var bill : rows.get("care_bill")) {
            var order = rows.get("care_order").get((int) (long) bill.get("order_id") - 1);
            assert order.get("status").equals(1) && order.get("amount").equals(bill.get("amount"));
        }
        assert count("device", "managed", 0) == 18 && count("alert_rule", "status", 0) == 1;
        for (var device : rows.get("device")) {
            assert device.get("product_name").equals("模拟智能手表");
            assert device.get("product_key").equals("qx-demo-band");
            assert device.get("iot_id").toString().startsWith("qx.demo.v1.band");
        }
        long pulses = count("device_data", "function_id", "HeartRate");
        assert pulses > 1500 && pulses == count("device_data", "function_id", "BodyTemp")
            && pulses == count("device_data", "function_id", "xueyang");
        Set<String> uniqueReadings = new HashSet<>();
        Map<Long, Set<String>> levels = new HashMap<>();
        Map<Long, Set<Object>> dates = new HashMap<>();
        for (var entry : rows.get("device_data")) {
            long which = (Long) entry.get("device_id");
            LocalDateTime at = (LocalDateTime) entry.get("alarm_time");
            assert !at.isAfter(now) && !((LocalDateTime) entry.get("create_time")).isAfter(now);
            assert uniqueReadings.add(which + "/" + entry.get("function_id") + "/" + at);
            if ("HeartRate".equals(entry.get("function_id"))) {
                String value = entry.get("data_value").toString();
                if (Integer.parseInt(value) <= 100) levels.computeIfAbsent(which, k -> new HashSet<>()).add(value);
                dates.computeIfAbsent(which, k -> new HashSet<>()).add(at.toLocalDate());
            }
        }
        assert levels.size() == 18 && levels.values().stream().allMatch(set -> set.size() >= 8);
        assert dates.values().stream().anyMatch(days -> days.size() < 29);
        assert dates.values().stream().anyMatch(days -> days.size() >= 29);
        for (var alert : rows.get("alert_data")) {
            assert Objects.equals(alert.get("duty_version"), 0) : "报警值班版本";
            assert Objects.equals(alert.get("owner_id"), alert.get("claimed_by")) : "负责人和首次接单人";
            for (String field : List.of("handover_to", "follow_due_at", "followed_at")) {
                assert alert.containsKey(field) && alert.get(field) == null : field;
            }
            assert uniqueReadings.contains(alert.get("device_id") + "/HeartRate/" + alert.get("alarm_time"));
            assert !((LocalDateTime) alert.get("create_time")).isAfter(now);
        }
        assert count("alert_rule", "alert_effective_period", "00:00:00~23:59:59") == 1;
        assert count("alert_data", "status", 1) == 36 && count("alert_data", "status", 0) == 3;
        assert count("alert_data", "status", 2) == 3 && rows.get("alert_response").size() == 42;
        for (String external : List.of("alert_delivery", "alert_duty_event", "stay_change")) {
            assert !rows.containsKey(external) : external;
        }
        for (var recipient : rows.get("alert_recipient")) {
            if ((long) recipient.get("user_id") == 1L) {
                var alert = rows.get("alert_data").get((int) (long) recipient.get("alert_id") - 1);
                assert samples.adminHistory && alert.get("status").equals(1);
            }
        }
        assert count("alert_recipient", "user_id", 1L) == (samples.adminHistory ? 36 : 0);
        for (var task : rows.get("care_task")) {
            var at = (LocalDateTime) task.get("scheduled_at");
            var stay = rows.get("check_in").get((int) (long) task.get("check_in_id") - 1);
            assert !at.isBefore((LocalDateTime) stay.get("start_date")) && !at.isAfter((LocalDateTime) stay.get("end_date"));
            assert at.plusHours(1).equals(task.get("due_at"));
            assert !at.isAfter(now);
            if (task.get("status").equals(0)) assert !at.plusHours(1).isAfter(now);
            assert task.get("executed_at") == null || !((LocalDateTime) task.get("executed_at")).isAfter(now);
        }
    }
}
