import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.LocalTime;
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
        boolean delayed = !pending && status == 1 && seed % 29 == 4
            && !at.plusMinutes(80).isAfter(now) && at.plusMinutes(80).isBefore(stay.until());
        LocalDateTime done = pending ? null : at.plusMinutes(delayed ? 63 + seed % 17 : 3 + seed % 12);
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
        if (status == 2 || pending || delayed) {
            data.add("care_reminder", "task_id,kind,created_at", id, status == 2 ? 1 : 2, status == 2 ? done : at.plusHours(1));
        }
    }

    private void order(Samples.Stay stay, int status) throws SQLException {
        int n = stay.seq();
        var project = data.projects.get(1 + (n + status) % 3);
        var planned = project.time().plusMinutes((n % 4) * 10L);
        var time = status == 0 ? now.toLocalDate().plusDays(1 + (n / 5) % 6).atTime(planned)
            : later(stay.since().toLocalDate().plusDays(1).atTime(planned),
                    now.toLocalDate().minusDays(1 + n % 28).atTime(planned));
        long operator = data.staff[2 + n % 2];
        LocalDateTime done = status == 1 ? time.plusMinutes(15 + (n * 11) % 26) : null;
        String[] feedback = {"已完成%s，家属可查看本次服务记录。", "按约定完成%s，长者反馈满意。",
            "根据长者意愿调整节奏，已完成%s。"};
        // 模拟升级前的订单。保留完成记录及账单，不补造开始、中止或评价信息。
        long id = data.add("care_order", "member_id,elder_id,check_in_id,link_id,project_id,project_name,unit,amount,"
            + "service_time,status,request_id,create_time,completed_at,completed_by,service_note,cancel_time,cancelled_by,"
            + "started_by,started_at,aborted_by,aborted_at,abort_reason,rating,review_note,reviewed_at",
            stay.member(), stay.elder(), stay.id(), stay.link(), project.id(), project.name(), "次", project.price(),
            time, status, Samples.MARK + ".service." + n + "." + status,
            status == 0 ? now.minusMinutes(17 + n * 7L) : time.minusHours(4 + n % 12),
            done, status == 1 ? operator : null, status == 1 ? String.format(feedback[n % 3], project.name()) : null,
            status == 2 ? time.minusHours(3) : null, status == 2 ? operator : null,
            null, null, null, null, null, null, null, null);
        if (done != null) {
            data.add("care_bill", "order_id,amount,create_time,confirmed_at",
                id, project.price(), done, n % 3 == 0 ? done.plusHours(2) : null);
        }
    }

    private void visits() throws SQLException {
        List<Samples.Stay> eligible = data.stays.stream()
            .filter(s -> s.active() && s.since().isBefore(now.minusDays(31))).toList();
        int next = 0;
        List<List<LocalTime>> sessionTimes = List.of(
            List.of(LocalTime.of(10, 30), LocalTime.of(9, 0), LocalTime.of(14, 0)),
            List.of(LocalTime.of(15, 30), LocalTime.of(10, 0), LocalTime.of(17, 0)));
        for (int offset = -28; offset <= 7; offset++) {
            if (offset < 0 && offset % 2 != 0) continue;
            for (int type = 0; type <= 1; type++) {
                for (int index = 0; index < (offset < 0 ? 1 : 3); index++) {
                    var time = now.toLocalDate().plusDays(offset).atTime(sessionTimes.get(type).get(index));
                    int capacity = type == 1 ? 5 + index : 3 + index;
                    boolean paused = type == 0 && offset == 1 && index == 1;
                    int booked = paused ? 0 : Math.floorMod(offset * 5 + type + 3 * index, capacity + 1);
                    boolean cancelled = offset < 0 && offset % 4 == 0;
                    long slot = data.add("reservation_slot", "visit_type,visit_time,capacity,booked,enabled,update_by,update_time",
                        type, time, capacity, booked, paused ? 0 : 1, data.staff[2], time.minusDays(8));
                    for (int k = 0; k < booked + (cancelled ? 1 : 0); k++) {
                        var stay = eligible.get(next++ % eligible.size());
                        var arrival = time.plusMinutes(3 + (k * 7 + next) % 22);
                        boolean missed = k == 0 && offset < 0 && offset % 6 == 0;
                        int status = k == booked ? 2 : !missed && arrival.isBefore(now) ? 1 : 0;
                        data.add("reservation", "member_id,slot_id,visit_type,visit_time,visitor_name,mobile_tail,family_name,"
                            + "elder_id,check_in_id,status,completed_by,completed_at,cancel_time", stay.member(), slot, type,
                            time, stay.relative(), stay.phone().substring(7), type == 0 ? stay.name() : null,
                            type == 1 ? stay.elder() : null, type == 1 ? stay.id() : null, status,
                            status == 1 ? data.staff[3] : null, status == 1 ? arrival : null,
                            status == 2 ? time.minusHours(2) : null);
                    }
                }
            }
        }
    }

    private static LocalDateTime later(LocalDateTime a, LocalDateTime b) {
        return a.isAfter(b) ? a : b;
    }
}
