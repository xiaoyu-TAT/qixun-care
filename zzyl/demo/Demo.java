import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.*;
import java.time.*;
import java.util.*;
import java.util.regex.Pattern;

/** 在单个开发库事务内导入、复核或撤销未改动的完整批次。 */
public final class Demo {
    private static final String CREATED = "create_by='" + Samples.MARK + "'";
    private static final String REMARK = "remark='" + Samples.MARK + "'";
    private static final String PREFIX = "'" + Samples.MARK + ".%'";
    // 这些表不会由导入器写入，发现关联时一律保留并停止操作。
    private static final Set<String> EXTERNAL = Set.of("sys_user_role", "sys_user_post", "nursing_elder",
        "care_duty", "device_command", "alert_delivery", "stay_change", "alert_duty_event");
    private static final Pattern PARENT = Pattern.compile("@([a-z_]+)");

    // 按依赖顺序定位样例，父级范围只接受此前查到的整数主键。额外的引用也会改变摘要。
    record Scope(String name, String keys, String condition) {
        Scope(String name, String condition) { this(name, "id", condition); }

        String where(Map<String, String> ids) {
            return PARENT.matcher(condition).replaceAll(m -> ids.get(m.group(1)));
        }

        void requireOwned() {
            require(!EXTERNAL.contains(name));
        }
    }

    static final List<Scope> TABLES = List.of(
        new Scope("sys_user", "user_id", CREATED + " or user_name like " + PREFIX),
        new Scope("sys_user_role", "user_id,role_id", "user_id in @sys_user"),
        new Scope("sys_user_post", "user_id,post_id", "user_id in @sys_user"),
        new Scope("nursing_project", CREATED),
        new Scope("nursing_plan", REMARK),
        new Scope("nursing_project_plan", REMARK + " or plan_id in @nursing_plan or project_id in @nursing_project"),
        new Scope("nursing_level", REMARK + " or plan_id in @nursing_plan"),
        new Scope("room_type", CREATED),
        new Scope("floor", CREATED),
        new Scope("room", CREATED + " or floor_id in @floor or room_type_id in @room_type"),
        new Scope("bed", CREATED + " or room_id in @room"),
        new Scope("elder", CREATED + " or bed_id in @bed or id_card_no like 'QXDEMO%'"),
        new Scope("check_in", CREATED + " or elder_id in @elder or bed_id in @bed"),
        new Scope("check_in_config", CREATED + " or check_in_id in @check_in or nursing_level_id in @nursing_level"),
        new Scope("contract", CREATED + " or check_in_id in @check_in or elder_id in @elder"),
        new Scope("stay_change", "check_in_id,revision", "check_in_id in @check_in"
            + " or old_bed_id in @bed or new_bed_id in @bed or operator_name like " + PREFIX
            + " or old_bed_number in (select bed_number from bed where id in @bed)"
            + " or new_bed_number in (select bed_number from bed where id in @bed)"
            + " or old_contract_number in (select contract_number from contract where id in @contract)"
            + " or new_contract_number in (select contract_number from contract where id in @contract)"),
        new Scope("health_assessment", CREATED + " or id_card like 'QXDEMO%'"),
        new Scope("family_member", "open_id like " + PREFIX),
        new Scope("family_watch_link", "member_id in @family_member or check_in_id in @check_in"),
        new Scope("nursing_elder", "elder_id,nursing_id", "elder_id in @elder or nursing_id in @sys_user"),
        new Scope("care_duty", "check_in_id,shift_no", "check_in_id in @check_in or user_id in @sys_user or operator_id in @sys_user"),
        new Scope("care_task", "check_in_id in @check_in or elder_id in @elder or plan_id in @nursing_plan"
            + " or project_id in @nursing_project or assignee_id in @sys_user or pending_to_id in @sys_user or executor_id in @sys_user"),
        new Scope("care_transfer", "task_id in @care_task or from_user_id in @sys_user or to_user_id in @sys_user or operator_id in @sys_user"),
        new Scope("care_reminder", "task_id,kind", "task_id in @care_task"),
        new Scope("reservation_slot", "update_by in @sys_user"),
        new Scope("reservation", "slot_id in @reservation_slot or member_id in @family_member or check_in_id in @check_in"
            + " or elder_id in @elder or completed_by in @sys_user"),
        new Scope("care_order", "request_id like " + PREFIX + " or member_id in @family_member or elder_id in @elder"
            + " or check_in_id in @check_in or link_id in @family_watch_link or project_id in @nursing_project"
            + " or completed_by in @sys_user or cancelled_by in @sys_user"
            + " or started_by in @sys_user or aborted_by in @sys_user"),
        new Scope("care_bill", "order_id in @care_order"),
        new Scope("device", CREATED + " or iot_id like " + PREFIX + " or bound_elder in @elder or bound_bed in @bed"
            + " or bound_room in @room or bound_floor in @floor"),
        new Scope("device_command", "iot_id like " + PREFIX),
        new Scope("device_data", "device_id in @device or iot_id like " + PREFIX),
        new Scope("alert_rule", CREATED + " or iot_id like " + PREFIX + " or product_key='qx-demo-band'"),
        new Scope("alert_data", "device_id in @device or iot_id like " + PREFIX + " or alert_rule_id in @alert_rule"
            + " or elder_id in @elder or report_check_in_id in @check_in or processor_id in @sys_user or claimed_by in @sys_user"
            + " or owner_id in @sys_user or handover_to in @sys_user"),
        new Scope("alert_duty_event", "alert_id in @alert_data or actor_id in @sys_user"
            + " or from_id in @sys_user or to_id in @sys_user"),
        new Scope("alert_response", "alert_id", "alert_id in @alert_data"),
        new Scope("alert_recipient", "alert_id,user_id", "alert_id in @alert_data or user_id in @sys_user"),
        new Scope("alert_delivery", "alert_id in @alert_data or user_id in @sys_user")
    );

    private final Connection db;

    Demo(Connection db) {
        this.db = db;
    }

    private long insert(String table, String columns, Object[] values) throws SQLException {
        String names = "`" + columns.replace(",", "`,`") + "`";
        String placeholders = String.join(",", Collections.nCopies(values.length, "?"));
        String sql = "insert into `" + table + "` (" + names + ") values (" + placeholders + ")";
        try (PreparedStatement statement = db.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            for (int i = 0; i < values.length; i++) statement.setObject(i + 1, values[i]);
            require(statement.executeUpdate() == 1);
            try (ResultSet keys = statement.getGeneratedKeys()) {
                return keys.next() ? keys.getLong(1) : 0;
            }
        }
    }

    private int count(String query) throws SQLException {
        try (Statement s = db.createStatement(); ResultSet r = s.executeQuery(query)) {
            r.next();
            return r.getInt(1);
        }
    }

    private record Snapshot(Map<String, Integer> counts, Map<String, String> conditions, String stamp) {}

    private Snapshot inspect() throws Exception {
        Map<String, Integer> counts = new LinkedHashMap<>();
        Map<String, String> filters = new LinkedHashMap<>(), ids = new HashMap<>();
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        for (Scope table : TABLES) {
            String where = table.where(ids);
            String name = table.name();
            StringJoiner members = new StringJoiner(",", "(", ")").setEmptyValue("(null)");
            String fields = fingerprintFields(name);
            String query = "select " + table.keys().split(",")[0] + ",sha2(json_array(" + fields + "),256)"
                + " from `" + name + "` where " + where + " order by " + table.keys();
            try (Statement s = db.createStatement(); ResultSet rows = s.executeQuery(query)) {
                digest.update(name.getBytes(StandardCharsets.UTF_8));
                digest.update(fields.getBytes(StandardCharsets.UTF_8));
                while (rows.next()) {
                    table.requireOwned();
                    members.add(Long.toString(rows.getLong(1)));
                    digest.update(rows.getBytes(2));
                    counts.merge(name, 1, Integer::sum);
                }
            }
            ids.put(name, members.toString());
            if (counts.containsKey(name)) filters.put(name, where);
        }
        // 新增字段和外部引用必须一起核验。旧批次保持原样，不覆盖原有摘要。
        return new Snapshot(counts, filters, "栖巡合成样例 v2 · " + HexFormat.of().formatHex(digest.digest()));
    }

    private String fingerprintFields(String name) throws SQLException {
        // 只传回主键与行摘要。校验记录占用楼层备注，单独核对每一层的备注。
        StringJoiner fields = new StringJoiner(",");
        try (Statement s = db.createStatement(); ResultSet empty = s.executeQuery("select * from `" + name + "` limit 0")) {
            ResultSetMetaData meta = empty.getMetaData();
            for (int i = 1; i <= meta.getColumnCount(); i++) {
                String column = meta.getColumnName(i);
                if (name.equals("floor") && column.equals("remark")) continue;
                if (column.equals("password")) fields.add("if(password='',1,0)");
                else fields.add("cast(`" + column.replace("`", "``") + "` as char character set utf8mb4)");
            }
        }
        return fields.toString();
    }

    private void verify(Snapshot snapshot) throws SQLException {
        require(snapshot.counts().getOrDefault("floor", 0) == 3);
        try (PreparedStatement statement = db.prepareStatement(
                "select count(*) from floor where " + CREATED + " and binary remark=binary ?")) {
            statement.setString(1, snapshot.stamp());
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                require(result.getInt(1) == 3);
            }
        }
    }

    private Snapshot seed(boolean adminHistory) throws Exception {
        if (adminHistory) require(count("select count(*) from sys_user where user_id=1 and status='0' and del_flag='0'") == 1);
        Samples samples = new Samples(LocalDateTime.now(ZoneId.of("Asia/Shanghai")), this::insert);
        samples.adminHistory = adminHistory;
        samples.generate();
        Snapshot created = inspect();
        require(samples.counts.equals(created.counts()));
        try (PreparedStatement statement = db.prepareStatement(
                "update floor set remark=?, update_time=update_time where " + CREATED + " and remark is null")) {
            statement.setString(1, created.stamp());
            require(statement.executeUpdate() == 3);
        }
        Snapshot saved = inspect();
        verify(saved);
        return saved;
    }

    private int inBatch(Snapshot snapshot, String table, String condition) throws SQLException {
        return count("select count(*) from " + table + " where (" + snapshot.conditions().get(table) + ") and " + condition);
    }

    private String summary(Snapshot snapshot) throws SQLException {
        int active = inBatch(snapshot, "check_in", "status=0");
        int completed = inBatch(snapshot, "care_order", "status=1");
        require(inBatch(snapshot, "bed", "bed_status=1") == active && snapshot.counts().get("care_bill") == completed);
        return "在住 " + active + "，待分配任务 " + inBatch(snapshot, "care_task", "status=0 and assignee_id is null")
            + "，待服务订单 " + inBatch(snapshot, "care_order", "status=0")
            + "，已完成报警 " + inBatch(snapshot, "alert_data", "status=1")
            + "，管理员可见历史 " + inBatch(snapshot, "alert_recipient", "user_id=1");
    }

    private void cleanup(Snapshot snapshot) throws SQLException {
        List<String> tables = new ArrayList<>(snapshot.conditions().keySet());
        Collections.reverse(tables);
        try (Statement statement = db.createStatement()) {
            for (String table : tables) {
                String where = snapshot.conditions().get(table);
                int removed = statement.executeUpdate("delete from `" + table + "` where " + where);
                require(removed == snapshot.counts().get(table));
            }
        }
    }

    private static void require(boolean condition) {
        if (!condition) throw new IllegalStateException();
    }

    private void execute(String action, boolean history) throws Exception {
        db.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
        db.setAutoCommit(false);
        try {
            require(count("select get_lock('zzyl.qixun.demo.v1',2)") == 1);
            String names = String.join("','", TABLES.stream().map(Scope::name).toList());
            require(count("select count(*) from information_schema.tables where table_schema=database()"
                + " and engine='InnoDB' and table_name in ('" + names + "')") == TABLES.size());
            Snapshot snapshot = inspect();
            String message;
            if (snapshot.counts().isEmpty()) {
                if (action.equals("apply")) {
                    snapshot = seed(history);
                    message = "已导入完整演示批次";
                } else {
                    message = "未发现演示批次";
                }
            } else {
                verify(snapshot);
                if (action.equals("cleanup")) {
                    cleanup(snapshot);
                    require(inspect().counts().isEmpty());
                    message = "已清理完整演示批次";
                } else {
                    if (action.equals("apply")) {
                        int recipients = snapshot.counts().get("alert_recipient");
                        require(history == (recipients > snapshot.counts().get("alert_data")));
                    }
                    message = "已有演示批次核验通过，未写入";
                }
            }
            if (!snapshot.counts().isEmpty() && !action.equals("cleanup")) message += "。" + summary(snapshot);
            db.commit();
            System.out.println(message);
            snapshot.counts().forEach((table, count) -> System.out.println(table + " " + count));
        } catch (Exception error) {
            db.rollback();
            throw error;
        }
    }

    public static void main(String[] args) {
        String port = System.getenv("ZZYL_DEMO_PORT");
        String password = System.getenv("ZZYL_DEMO_PASSWORD");
        boolean history = args.length == 2 && args[0].equals("apply") && args[1].equals("--admin-history");
        if ((!history && args.length != 1) || !Set.of("apply", "verify", "cleanup").contains(args[0])
                || !"development".equals(System.getenv("ZZYL_DEMO_ENV")) || port == null || !port.matches("[1-9][0-9]{0,4}")
                || Integer.parseInt(port) > 65535 || password == null || password.isBlank()) {
            System.err.println("请核对操作，并显式提供开发环境标记、回环端口与运行时数据库口令。");
            System.exit(2);
        }
        String url = "jdbc:mysql://127.0.0.1:" + port + "/zzyl?sslMode=REQUIRED&connectionTimeZone=%2B08:00"
            + "&forceConnectionTimeZoneToSession=true&characterEncoding=utf8&connectTimeout=5000&socketTimeout=30000";
        try (Connection db = DriverManager.getConnection(url, "zzyl", password)) {
            new Demo(db).execute(args[0], history);
        } catch (IllegalStateException conflict) {
            System.err.println("未能独占执行，或批次标记、关联及内容不符，请保留现状并核对变更。");
            System.exit(3);
        } catch (Exception error) {
            if (error instanceof SQLException sql && sql.getErrorCode() == 1062) {
                System.err.println("目标库已有同名项目、设施或预约时段，已停止导入，请保留原数据并核对冲突。");
            } else {
                System.err.println("样例操作未完成，请检查开发库连接、权限及迁移版本，再执行核验。");
            }
            System.exit(4);
        }
    }
}
