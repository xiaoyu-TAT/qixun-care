package com.zzyl.nursing.care;

import com.zzyl.nursing.care.mapper.CareTaskMapper;
import com.zzyl.nursing.care.mapper.CareTaskMapper.Item;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.Getter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 按入住记录生成当日护理任务，处理失效待办和超时提醒。
 *
 * @author zzyl
 */
@Service
public class CarePlanner
{
    private static final String INVALID_GRACE_MINUTES_MESSAGE = "护理超时提醒时限应大于零分钟。";
    private static final int HOURS_PER_SHIFT = 8;

    private final CareTaskMapper tasks;
    private final int graceMinutes;

    public CarePlanner(CareTaskMapper tasks, @Value("${ZZYL_CARE_GRACE_MINUTES:60}") int graceMinutes)
    {
        this.tasks = tasks;
        if (graceMinutes <= 0)
        {
            throw new IllegalArgumentException(INVALID_GRACE_MINUTES_MESSAGE);
        }
        this.graceMinutes = graceMinutes;
    }

    @Getter
    public static class Result
    {
        private int created;
        private int closed;
        private final Set<String> invalid = new LinkedHashSet<>();
        private final Set<SkippedProject> skipped = new LinkedHashSet<>();
        private final Set<Long> failedStayIds = new LinkedHashSet<>();

        public void add(Result next)
        {
            created += next.created;
            closed += next.closed;
            invalid.addAll(next.invalid);
            skipped.addAll(next.skipped);
            failedStayIds.addAll(next.failedStayIds);
        }

        public int getFailed()
        {
            return failedStayIds.size();
        }
    }

    @lombok.Value
    public static class SkippedProject
    {
        Long planId;
        String planName;
        Long projectId;
        String projectName;
        String reason;
    }

    @Transactional(rollbackFor = Exception.class)
    public Result generate(Long id, LocalDateTime now)
    {
        Result result = new Result();
        // 同一入住的手动补排与定时生成共用行锁，锁后才读取已生成的时点。
        if (tasks.lockStay(id) == null)
        {
            return result;
        }
        CareTaskMapper.Stay stay = tasks.activeStay(id, now);
        if (stay == null)
        {
            tasks.stopTransfers(id, now);
            result.closed = tasks.voidOpen(id);
            return result;
        }

        LocalDateTime start = now.toLocalDate().atStartOfDay();
        Map<Integer, CareTaskMapper.Duty> duties = null;
        for (Item item : tasks.unscheduled(id, start, start.plusDays(1)))
        {
            List<LocalTime> times;
            try
            {
                times = CareSchedule.times(stay.getStartDate().toLocalDate(), now.toLocalDate(),
                    item.getCycle(), item.getFrequency(), item.getExpression());
            }
            catch (IllegalArgumentException e)
            {
                result.invalid.add(item.getPlanName() + " · " + item.getProjectName());
                result.skipped.add(new SkippedProject(item.getPlanId(), item.getPlanName(),
                    item.getProjectId(), item.getProjectName(), e.getMessage()));
                continue;
            }

            for (LocalTime time : times)
            {
                LocalDateTime at = now.toLocalDate().atTime(time);
                if (at.isBefore(stay.getEffectiveFrom()) || at.isAfter(stay.getEffectiveUntil()))
                {
                    continue;
                }
                if (item.getChangedAt() != null && at.isBefore(item.getChangedAt()))
                {
                    continue;
                }
                // 仅在本次入住确实有新任务时复核分工，空轮仍检查全部跨日待办。
                if (duties == null)
                {
                    // 定时和手动补排都传入上海本地时间，同一轮仅生成同一任务日的时点。
                    List<CareTaskMapper.Duty> dayDuties = tasks.duties(id, at.getDayOfWeek().getValue());
                    duties = new HashMap<>(dayDuties.size());
                    for (CareTaskMapper.Duty duty : dayDuties)
                    {
                        duties.put(duty.getShiftNo(), duty);
                    }
                }
                CareTask task = new CareTask();
                task.setCheckInId(id);
                task.setElderId(stay.getElderId());
                task.setPlanId(item.getPlanId());
                task.setPlanName(item.getPlanName());
                task.setProjectId(item.getProjectId());
                task.setProjectName(item.getProjectName());
                task.setScheduledAt(at);
                task.setDueAt(at.plusMinutes(graceMinutes));
                task.setShiftNo(at.getHour() / HOURS_PER_SHIFT);
                CareTaskMapper.Duty duty = duties.get(task.getShiftNo());
                if (duty != null)
                {
                    task.setAssigneeId(duty.getUserId());
                }
                result.created += tasks.insert(task);
                if (duty != null)
                {
                    tasks.transfer(task.getId(), 2, null, duty.getUserId(), duty.getOperatorId(), now);
                }
            }
        }
        tasks.overdueReminders(id, now);
        return result;
    }
}
