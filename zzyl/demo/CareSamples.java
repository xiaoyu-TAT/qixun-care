import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;

/** 护理执行和家属服务共用本次入住、项目价格及关联关系。 */
final class CareSamples {
    private final Samples data;
    private final LocalDateTime now;

    CareSamples(Samples data) {
        this.data = data;
        this.now = data.now;
    }

    void generate() throws SQLException {
        for (Samples.Stay stay : data.stays) {
            for (int days = 29; days >= 0; days--) {
                var plan = stay.plan();
                for (int j = 0; j < plan.projects().size(); j++) {
                    var project = plan.projects().get(j);
                    var at = now.toLocalDate().minusDays(days).atTime(project.time());
                    String weekday = Integer.toString(at.getDayOfWeek().getValue());
                    if (at.isBefore(stay.since()) || at.isAfter(stay.until()) || at.plusMinutes(15).isAfter(now)) continue;
                    if (Samples.weekdays(data.plans.indexOf(plan), j).contains(weekday)) task(stay, project, at, days);
                }
            }
            if (stay.active()) {
                order(stay, stay.seq() % 7 == 0 ? 2 : 1);
                if (stay.seq() % 5 == 2) order(stay, 0);
            }
        }
        visits();
    }

    private void task(Samples.Stay stay, Samples.Project project, LocalDateTime at, int days) throws SQLException {
        int shift = at.getHour() / 8;
        int seed = stay.seq() * 31 + days * 7;
        // 待办全部是已有提醒的未分配任务。未来事宜由预约和订单展示。
        boolean pending = days <= 1 && stay.active() && stay.seq() < 6 && !at.plusHours(1).isAfter(now);
        boolean handoff = !pending && seed % 13 == 1;
        int status = pending ? 0 : seed % 47 == 3 ? 2 : 1;
        long owner = data.staff[shift * 2 + seed % 2];
        LocalDateTime done = pending ? null : at.plusMinutes(3 + seed % 12);
        String note = status == 0 ? null : status == 2 ? "本人希望改期，已记录并通知当班同事（演）"
            : new String[]{"已按本人习惯完成，反馈舒适。", "按计划完成，已整理环境。", "经本人同意完成，过程顺利。"}[seed % 3];
        long id = data.add("care_task", "check_in_id,elder_id,plan_id,plan_name,project_id,project_name,"
            + "scheduled_at,due_at,shift_no,assignee_id,status,executed_at,executor_id,note,version,created_at",
            stay.id(), stay.elder(), stay.plan().id(), stay.plan().name(), project.id(), project.name(),
            at, at.plusHours(1), shift, pending ? null : owner, status, done, pending ? null : owner,
            note, pending ? 0 : handoff ? 3 : 2, later(stay.since(), at.toLocalDate().atStartOfDay()));
        if (handoff) {
            long previous = data.staff[(shift * 2 + 5) % data.staff.length];
            LocalDateTime transfer = later(stay.since(), at.toLocalDate().atTime(shift * 8, 0));
            data.add("care_transfer", "task_id,kind,from_user_id,to_user_id,operator_id,created_at,confirmed_at",
                id, 1, previous, owner, previous, transfer, transfer.plusMinutes(8));
        }
        if (status == 2 || pending) {
            data.add("care_reminder", "task_id,kind,created_at", id, pending ? 2 : 1, pending ? at.plusHours(1) : done);
        }
    }

    private void order(Samples.Stay stay, int status) throws SQLException {
        int n = stay.seq();
        var project = data.projects.get(1 + (n + status) % 3);
        var time = status == 0 ? now.toLocalDate().plusDays(1 + n % 5).atTime(15, 0)
            : later(stay.since().plusDays(1), now.toLocalDate().minusDays(1 + n % 28).atTime(14, 30));
        long operator = data.staff[2 + n % 2];
        LocalDateTime done = status == 1 ? time.plusMinutes(23) : null;
        long id = data.add("care_order", "member_id,elder_id,check_in_id,link_id,project_id,project_name,unit,amount,"
            + "service_time,status,request_id,create_time,completed_at,completed_by,service_note,cancel_time,cancelled_by",
            stay.member(), stay.elder(), stay.id(), stay.link(), project.id(), project.name(), "次", project.price(),
            time, status, Samples.MARK + ".service." + n + "." + status, status == 0 ? now.minusHours(1) : time.minusHours(8),
            done, status == 1 ? operator : null, status == 1 ? "已完成" + project.name() + "，长者反馈满意。" : null,
            status == 2 ? time.minusHours(3) : null, status == 2 ? operator : null);
        if (done != null) {
            data.add("care_bill", "order_id,amount,create_time,confirmed_at",
                id, project.price(), done, n % 3 == 0 ? done.plusHours(2) : null);
        }
    }

    private void visits() throws SQLException {
        List<Samples.Stay> eligible = data.stays.stream()
            .filter(s -> s.active() && s.since().isBefore(now.minusDays(31))).toList();
        int next = 0;
        for (int offset = -28; offset <= 7; offset++) {
            if (offset < 0 && offset % 2 != 0) continue;
            for (int type = 0; type <= 1; type++) {
                var time = now.toLocalDate().plusDays(offset).atTime(type == 1 ? 15 : 10, 30);
                int capacity = type == 1 ? 5 : 3;
                int booked = Math.floorMod(offset * 5 + type, capacity + 1);
                boolean cancelled = offset < 0 && offset % 4 == 0;
                boolean completed = time.plusMinutes(12).isBefore(now);
                long slot = data.add("reservation_slot", "visit_type,visit_time,capacity,booked,enabled,update_by,update_time",
                    type, time, capacity, booked, 1, data.staff[2], now.minusDays(30));
                for (int k = 0; k < booked + (cancelled ? 1 : 0); k++) {
                    var stay = eligible.get(next++ % eligible.size());
                    int status = k == booked ? 2 : completed ? 1 : 0;
                    data.add("reservation", "member_id,slot_id,visit_type,visit_time,visitor_name,mobile_tail,family_name,"
                        + "elder_id,check_in_id,status,completed_by,completed_at,cancel_time", stay.member(), slot, type,
                        time, stay.relative(), stay.phone().substring(7), type == 0 ? stay.name() : null,
                        type == 1 ? stay.elder() : null, type == 1 ? stay.id() : null, status,
                        status == 1 ? data.staff[3] : null, status == 1 ? time.plusMinutes(12) : null,
                        status == 2 ? time.minusHours(2) : null);
                }
            }
        }
    }

    private static LocalDateTime later(LocalDateTime a, LocalDateTime b) {
        return a.isAfter(b) ? a : b;
    }
}
