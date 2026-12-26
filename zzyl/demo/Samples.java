import java.sql.SQLException;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** 只使用程序内定义的合成素材。预览与实际导入使用相同的业务生成逻辑。 */
final class Samples {
    static final String MARK = "qx.demo.v1";
    static final String[] STAFF = {"晨班·晓晴", "晨班·明达", "日班·文静", "日班·安和", "晚班·月宁", "晚班·思远"};

    @FunctionalInterface
    interface Sink {
        long insert(String table, String columns, Object[] values) throws SQLException;
    }

    record Project(long id, String name, int price, LocalTime time) {}
    record Plan(long id, long level, String name, String grade, int fee, List<Project> projects) {}
    record Stay(int seq, long id, long elder, long member, long link, String name, String relative,
                String phone, long bed, String number, LocalDateTime since, LocalDateTime until, boolean active, Plan plan) {}

    final LocalDateTime now;
    final Map<String, Integer> counts = new LinkedHashMap<>();
    final List<Stay> stays = new ArrayList<>();
    final List<Project> projects = new ArrayList<>();
    final List<Plan> plans = new ArrayList<>();
    final long[] staff = new long[STAFF.length];
    private final Sink sink;
    boolean adminHistory;

    Samples(LocalDateTime now, Sink sink) {
        this.now = now.withNano(0);
        this.sink = sink;
    }

    long add(String table, String columns, Object... values) throws SQLException {
        int n = counts.merge(table, 1, Integer::sum);
        return sink == null ? n : sink.insert(table, columns, values);
    }

    public static void main(String[] args) throws SQLException {
        Samples samples = new Samples(LocalDateTime.now(ZoneId.of("Asia/Shanghai")), null);
        samples.adminHistory = args.length == 2 && args[1].equals("--admin-history");
        if (args.length > 1 && !samples.adminHistory) {
            System.err.println("预览仅支持 --admin-history 选项。");
            System.exit(2);
        }
        samples.generate();
        System.out.println("合成样例预览，未访问数据库");
        samples.counts.forEach((table, count) -> System.out.println(table + " " + count));
    }

    void generate() throws SQLException {
        for (int i = 0; i < STAFF.length; i++) {
            // 仅供历史记录显示。停用，无口令、无授权、无联系方式。
            staff[i] = add("sys_user", "user_name,nick_name,status,sex,create_by,create_time,remark",
                MARK + ".staff" + i, STAFF[i] + "（演）", "1", "2", MARK, now.minusYears(1), "演示历史班组，禁止启用");
        }
        catalogue();
        residence();
        new CareSamples(this).generate();
        new MonitorSamples(this).generate();
    }

    private void catalogue() throws SQLException {
        String[] names = {"晨间梳洗", "餐前准备", "午后阅读", "步行陪伴", "晚间整理", "夜间巡视"};
        int[] prices = {16, 12, 24, 30, 18, 15};
        String[] times = {"06:45", "10:55", "14:20", "15:30", "18:20", "03:35"};
        LocalDateTime start = now.minusYears(1);
        for (int i = 0; i < names.length; i++) {
            String name = names[i] + "（演）";
            long id = add("nursing_project", "name,order_no,unit,price,status,create_by,create_time,nursing_requirement",
                name, 70 + i, "次", prices[i], 1, MARK, start, "先征得本人同意，完成后登记反馈。演示项目。");
            projects.add(new Project(id, name, prices[i], LocalTime.parse(times[i])));
        }
        String[] grades = {"悦享陪伴", "暖心协助", "细致照护"};
        int[][] assignments = {{0, 2, 4}, {0, 3, 5}, {0, 1, 5}};
        for (int i = 0; i < grades.length; i++) {
            String name = grades[i] + "周计划（演）", grade = grades[i] + "（演）";
            // 保留历史项目与执行记录，暂停演示计划，避免日常调度不断补排。
            long plan = add("nursing_plan", "plan_name,sort_no,status,create_time,remark", name, 70 + i, 0, start, MARK);
            List<Project> entries = new ArrayList<>();
            for (int order : assignments[i]) {
                Project project = projects.get(order);
                add("nursing_project_plan",
                    "plan_id,project_id,execute_time,execute_cycle,execute_frequency,create_time,update_time,remark",
                    plan, project.id(), weekdays(i, entries.size()) + "@" + project.time(), 1,
                    weekdays(i, entries.size()).split("/").length, start, start, MARK);
                entries.add(project);
            }
            int fee = 1250 + 550 * i;
            long level = add("nursing_level", "name,plan_id,fee,status,description,create_time,remark",
                grade, plan, fee, 1, "按周安排分班照护服务", start, MARK);
            plans.add(new Plan(plan, level, name, grade, fee, entries));
        }
    }

    static String weekdays(int level, int entry) {
        String[][] days = {{"1", "3", "6"}, {"2/5", "4/7", "1"}, {"1/4", "2/5/7", "1/2/3/4/5/6/7"}};
        return days[level][entry];
    }

    private void residence() throws SQLException {
        String[] types = {"向阳单人间", "庭景双人间", "邻里三人间"};
        String[] details = {"独立起居区，靠窗阅读角", "双床分区，独立卫浴", "共享会客区，床边储物柜"};
        int[] prices = {3980, 2850, 2180};
        long[] type = new long[types.length];
        for (int i = 0; i < type.length; i++) {
            type[i] = add("room_type", "name,bed_count,price,introduction,create_by",
                types[i] + "（演）", i + 1, prices[i], details[i], MARK);
        }
        String[] floors = {"桂园一层", "桂园二层", "兰庭一层"};
        for (int i = 0; i < floors.length; i++) {
            long floor = add("floor", "name,code,create_by", floors[i] + "（演）", 71 + i, MARK);
            int index = 0;
            for (int j = 1; j <= 14; j++) {
                int k = j <= 2 ? 0 : j <= 11 ? 1 : 2;
                String code = String.format(Locale.ROOT, "QX-%s%02d", new String[]{"A1", "A2", "B1"}[i], j);
                long room = add("room", "floor_id,room_type_id,code,sort,create_by", floor, type[k], code, j, MARK);
                for (int n = 1; n <= k + 1; n++, index++) {
                    String number = code + "-" + n;
                    boolean active = index < 24;
                    long bed = add("bed", "room_id,bed_number,bed_status,sort,create_by", room, number, active ? 1 : 0, n, MARK);
                    if (index < 27) admit(i * 27 + index, bed, number, prices[k], active);
                }
            }
        }
    }

    private void admit(int i, long bed, String number, int price, boolean active) throws SQLException {
        String surname = "周林沈顾苏程陆方许梁蒋冯赵唐陈".substring(i % 15, i % 15 + 1);
        String[] given = {"书宁", "景行", "兰心", "远之", "静宜", "明章"};
        String name = surname + given[i / 15] + "（演）";
        String relative = surname + new String[]{"佳音", "知远", "晨悦", "启明"}[i % 4] + "（演）";
        String phone = String.format(Locale.ROOT, "0000000%04d", 3001 + i);
        LocalDateTime day = now.toLocalDate().atTime(9, i % 50);
        LocalDateTime since = day.minusDays(active && i % 6 == 0 ? 3 + i % 26 : 42 + 7 * i % 180);
        LocalDateTime until = active ? since.plusYears(1) : day.minusDays(2 + i * 11 % 26);
        LocalDate birth = since.toLocalDate().minusYears(67 + (i * 11 % 24)).minusDays(3L * i);
        String card = "QXDEMO" + birth.format(DateTimeFormatter.BASIC_ISO_DATE) + String.format(Locale.ROOT, "%04d", i + 1);
        Plan plan = plans.get(i % plans.size());
        long elder = add("elder", "name,id_card_no,sex,birthday,status,bed_id,bed_number,create_time,create_by",
            name, card, i % 2, birth, active ? 1 : 2, active ? bed : null, active ? number : null, since, MARK);
        String family = "[{\"name\":\"" + relative + "\",\"phone\":\"" + phone + "\",\"kinship\":\"0\"}]";
        long id = add("check_in", "elder_name,elder_id,id_card_no,start_date,end_date,nursing_level_name,bed_id,"
            + "bed_number,status,remark,create_time,create_by", name, elder, card, since, until,
            plan.grade(), bed, number, active ? 0 : 1, family, since, MARK);
        add("check_in_config", "check_in_id,nursing_level_id,nursing_level_name,fee_start_date,fee_end_date,"
            + "deposit,nursing_fee,bed_fee,create_time,create_by", id, plan.level(), plan.grade(), since, until,
            2000 + i % 3 * 500, plan.fee(), price, since, MARK);
        add("contract", "check_in_id,elder_id,elder_name,contract_name,contract_number,agreement_path,"
            + "third_party_name,third_party_phone,sign_date,start_date,end_date,status,create_time,create_by",
            id, elder, name, "栖巡体验区入住协议（演）", "QX-DEMO-" + (3001 + i), "", relative, phone,
            since.minusHours(1), since, until, active ? 1 : 2, since, MARK);
        long member = add("family_member", "open_id,name,phone,create_time", MARK + ".family" + i, relative, phone, since);
        long link = add("family_watch_link", "member_id,check_in_id,remark,create_time", member, id,
            i % 2 == 0 ? "父亲" : "母亲", since.plusHours(2));
        stays.add(new Stay(i, id, elder, member, link, name, relative, phone, bed, number, since, until, active, plan));
        assessment(i, name, card, birth, plan, since);
    }

    private void assessment(int i, String name, String card, LocalDate birth, Plan plan, LocalDateTime since)
            throws SQLException {
        int score = 92 - i % 3 * 12 - i % 7;
        String risk = new String[]{"healthy", "caution", "risk"}[i % 3];
        String distribution = "{\"healthy\":" + (score - 10) + ",\"caution\":" + (100 - score)
            + ",\"risk\":7,\"danger\":2,\"severeDanger\":1}";
        String systems = "{\"breathingSystem\":86,\"digestiveSystem\":83,\"endocrineSystem\":79,"
            + "\"immuneSystem\":84,\"circulatorySystem\":" + score + ",\"urinarySystem\":81,"
            + "\"motionSystem\":" + (score - 5) + ",\"senseSystem\":80}";
        LocalDate date = since.toLocalDate().minusDays(3);
        add("health_assessment", "elder_name,id_card,birth_date,age,gender,health_score,risk_level,"
            + "suggestion_for_admission,nursing_level_name,admission_status,total_check_date,"
            + "physical_exam_institution,physical_report_url,assessment_time,report_summary,disease_risk,"
            + "abnormal_analysis,system_score,create_by,create_time", name, card, birth,
            Period.between(birth, date).getYears(), i % 2, score, risk, 0, plan.grade(), 0, date, "栖巡体验评估室（演）",
            "demo/assessment-" + i + ".pdf", since.minusDays(2), "纯合成评估，按" + plan.name() + "演示日常活动安排。",
            distribution, "[]", systems, MARK, since.minusDays(2));
    }
}
