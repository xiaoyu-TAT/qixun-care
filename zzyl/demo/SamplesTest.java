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
        return entries.size();
    }

    static long count(String table, String field, Object value) {
        return rows.get(table).stream().filter(row -> Objects.equals(row.get(field), value)).count();
    }

    public static void main(String[] args) throws Exception {
        Samples samples = new Samples(NOW, SamplesTest::record);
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
            assert elder.get("id_card_no").toString().matches("DEMO[0-9]{14}");
            assert elder.get("name").toString().endsWith("（演）");
        }
        for (Map<String, Object> family : rows.get("family_member")) {
            assert family.get("phone").toString().matches("0000000[0-9]{4}");
        }
        System.out.println("合成样例离线检查通过");
    }
}
