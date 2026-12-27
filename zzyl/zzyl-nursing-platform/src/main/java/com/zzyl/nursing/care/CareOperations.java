package com.zzyl.nursing.care;

import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.care.mapper.CareTaskMapper;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 处理护理任务的分配、执行和交接班，写入前核对当前入住和任务版本。
 *
 * @author zzyl
 */
@Service
@Transactional(rollbackFor = Exception.class)
@RequiredArgsConstructor
public class CareOperations
{
    private final CareTaskMapper tasks;

    @Transactional(readOnly = true)
    public List<CareTask> list(CareQuery query, Long user, boolean manager, LocalDateTime now)
    {
        return tasks.list(query, user, manager, now);
    }

    public List<CareTaskMapper.Nurse> nurses(Long id, Long user, boolean manager, LocalDateTime now)
    {
        CareTask task = current(id, null, now);
        if (!manager)
        {
            requireOwner(task, user);
        }
        return tasks.nurses(task.getCheckInId());
    }

    public void assign(Long id, Long operator, CareRequest.Assignment form, LocalDateTime now)
    {
        CareTask task = current(id, form.getVersion(), now);
        Long nurse = form.getUserId();
        requireNurse(nurse);
        if (nurse.equals(task.getAssigneeId()) && !form.isSaveDuty())
        {
            throw new ServiceException("该员工已负责此任务，请选择其他护理员。");
        }
        if (task.getPendingToId() != null)
        {
            changed(tasks.cancelTransfer(id, now));
        }
        changed(tasks.assign(task, nurse));
        if (form.isSaveDuty())
        {
            tasks.saveDuty(task.getCheckInId(), task.getShiftNo(), nurse, operator, now);
        }
        tasks.transfer(id, 0, task.getAssigneeId(), nurse, operator, now);
    }

    public void execute(Long id, Long user, CareRequest.Execution form, LocalDateTime now)
    {
        CareTask task = current(id, form.getVersion(), now);
        requireOwner(task, user);
        if (now.isBefore(task.getScheduledAt()))
        {
            throw new ServiceException("尚未到计划执行时间，请到时再记录。");
        }
        String note = form.getNote() == null ? "" : form.getNote().strip();
        if (form.getAbnormal() && note.isEmpty())
        {
            throw new ServiceException("请填写异常情况，再提交执行记录。");
        }
        // 交班尚未确认时原责任人仍可执行。完成后原交班申请一并失效。
        if (task.getPendingToId() != null)
        {
            changed(tasks.cancelTransfer(id, now));
        }
        changed(tasks.execute(task, user, form.getAbnormal() ? 2 : 1, note, now));
        if (form.getAbnormal())
        {
            tasks.exceptionReminder(id, now);
        }
    }

    public void handover(Long id, Long user, CareRequest.Target form, LocalDateTime now)
    {
        CareTask task = current(id, form.getVersion(), now);
        requireOwner(task, user);
        if (task.getPendingToId() != null)
        {
            throw new ServiceException("交班正在等待确认，如需更换人员请先撤回。");
        }
        if (user.equals(form.getUserId()))
        {
            throw new ServiceException("不能向本人交班，请选择其他护理员。");
        }
        requireNurse(form.getUserId());
        changed(tasks.pending(task, form.getUserId()));
        tasks.transfer(id, 1, user, form.getUserId(), user, now);
    }

    public void confirm(Long id, Long user, CareRequest form, LocalDateTime now)
    {
        CareTask task = current(id, form.getVersion(), now);
        if (!user.equals(task.getPendingToId()))
        {
            throw new ServiceException("你不是本次交班的接收人，请返回本人的待接班列表。", 403);
        }
        requireNurse(user);
        changed(tasks.confirmTransfer(id, user, now));
        changed(tasks.assign(task, user));
    }

    public void withdraw(Long id, Long user, CareRequest form, LocalDateTime now)
    {
        CareTask task = current(id, form.getVersion(), now);
        requireOwner(task, user);
        if (task.getPendingToId() == null)
        {
            throw conflict();
        }
        changed(tasks.cancelTransfer(id, now));
        changed(tasks.pending(task, null));
    }

    @Transactional(readOnly = true)
    public List<CareTaskMapper.Transfer> history(Long id, Long user, boolean manager, LocalDateTime now)
    {
        return tasks.history(id, user, manager, now);
    }

    /**
     * 先锁入住再锁任务，保持与生成、过期处理相同的顺序。
     *
     * @param id 护理任务编号
     * @param version 提交时的任务版本，查询可分配护理员时传入 {@code null}
     * @param now 核对入住有效期的时间
     * @return 仍待执行且通过版本校验的任务
     */
    private CareTask current(Long id, Integer version, LocalDateTime now)
    {
        Long stay = tasks.lockTaskStay(id);
        if (stay == null || tasks.activeStay(stay, now) == null)
        {
            throw new ServiceException("护理任务或入住已失效，请刷新任务列表。");
        }
        CareTask task = tasks.lockTask(id);
        if (task == null || task.getStatus() != 0)
        {
            throw conflict();
        }
        if (version != null && !version.equals(task.getVersion()))
        {
            throw conflict();
        }
        return task;
    }

    private void requireOwner(CareTask task, Long user)
    {
        if (!user.equals(task.getAssigneeId()))
        {
            throw new ServiceException("你不是本任务的负责人，请返回本人的任务列表。", 403);
        }
        requireNurse(user);
    }

    private void requireNurse(Long user)
    {
        if (tasks.lockNurse(user) == null)
        {
            throw new ServiceException("护理员已停用或缺少执行权限，请联系主管重新分配。");
        }
    }

    private static ServiceException conflict()
    {
        return new ServiceException("护理任务已发生变化，请刷新列表后重试。");
    }

    private static void changed(int rows)
    {
        if (rows != 1)
        {
            throw conflict();
        }
    }
}
