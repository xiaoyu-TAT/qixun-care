package com.zzyl.nursing.service;

import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.care.mapper.CareTaskMapper;
import com.zzyl.nursing.domain.Bed;
import com.zzyl.nursing.domain.Room;
import com.zzyl.nursing.dto.AbstractStayChange;
import com.zzyl.nursing.mapper.CheckInMapper;
import com.zzyl.nursing.mapper.FacilityMapper;
import com.zzyl.nursing.mapper.StayLifecycleMapper;
import com.zzyl.nursing.vo.StayTimeline;
import com.zzyl.nursing.vo.StayTimeline.Change;
import com.zzyl.nursing.vo.StayTimeline.Pending;
import com.zzyl.nursing.vo.StayTimeline.Review;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 锁定入住记录后核对版本，办理续签、换床或退住并留存变更前的资料。
 *
 * @author zzyl
 */
@Service
@RequiredArgsConstructor
public class StayLifecycleService
{
    /** 与 CheckInMapper 中的 stayState 查询结果一致，预留和在住均可换床。 */
    private static final List<String> MOVABLE_STAY_STATES = List.of("RESERVED", "ACTIVE");
    private static final String CONTRACT_TERMINATED = "TERMINATED";
    private static final String STAY_EXPIRED = "EXPIRED";
    private static final String STAY_CLOSED = "CLOSED";
    private static final String STAY_NEEDS_REVIEW = "REVIEW";
    private static final String STAY_OR_CONFIG_MISSING = "找不到该入住记录或配置，请刷新后核对。";

    private final StayLifecycleMapper mapper;
    private final CheckInMapper checkIns;
    private final FacilityMapper facilities;
    private final ContractNumberGenerator numbers;
    private final CareTaskMapper care;

    @PreAuthorize("@ss.hasPermi('nursing:checkIn:query')")
    @Transactional(readOnly = true)
    public StayTimeline timeline(Long id)
    {
        StayTimeline stay = current(id, false);
        stay.setChanges(mapper.changes(id));
        return stay;
    }

    @Transactional(readOnly = true)
    public Review review(Long id)
    {
        StayTimeline stay = current(id, false);
        requireOpen(stay);
        return pending(stay, false);
    }

    @Transactional(rollbackFor = Exception.class)
    public int renew(Long id, AbstractStayChange.Renew form, String operator)
    {
        StayTimeline stay = lock(id, form);
        if (CONTRACT_TERMINATED.equals(stay.getStayState()))
        {
            throw new ServiceException("合同已终止，请核对退住手续。");
        }
        Change change = change(stay, "RENEW", operator);
        if (form.getSignDate().isAfter(change.getChangedAt()))
        {
            throw new ServiceException("签约时间不能晚于当前时间，请重新选择。");
        }
        if (!form.getEndDate().isAfter(stay.getEndDate()) || !form.getEndDate().isAfter(stay.getStayUntil())
            || !form.getEndDate().isAfter(change.getChangedAt()) || form.getEndDate().isBefore(stay.getFeeEndDate()))
        {
            throw new ServiceException("请延长入住和合同期限，新的截止时间不得早于原计费截止时间。");
        }
        String number = numbers.next(change.getChangedAt());
        // 同秒重启后，原编号仍属于这一行，唯一索引无法识别原地复用。
        if (number.equals(stay.getContractNumber()))
        {
            number = numbers.next(change.getChangedAt());
        }
        change.setNewContractNumber(number);
        change.setNewContractUntil(form.getEndDate());
        // 排期可能尚未清理旧任务，锁定后到办理时也可能刚好跨过截止秒。
        if (STAY_EXPIRED.equals(stay.getStayState()) || change.getChangedAt().isAfter(stay.getEndDate())
            || change.getChangedAt().isAfter(stay.getStayUntil()))
        {
            change.setCancelledTasks(cancelOpenCare(id, change.getChangedAt()));
        }
        requireOne(mapper.archive(id, null, change));
        requireOne(mapper.renew(id, form, change));
        requireOne(mapper.extendStay(id, change));
        requireOne(mapper.updateFees(id, change));
        return 1;
    }

    @Transactional(rollbackFor = Exception.class)
    public int move(Long id, AbstractStayChange.Move form, String operator)
    {
        StayTimeline stay = lock(id, form);
        if (!MOVABLE_STAY_STATES.contains(stay.getStayState()))
        {
            throw new ServiceException("合同已到期或终止，请先核对续签或退住手续。");
        }
        Long target = form.getBedId();
        if (checkIns.occupy(target, operator) != 1)
        {
            throw new ServiceException("新床位已被占用或不存在，请刷新并选择空闲床位。");
        }
        Bed bed = facilities.bed(target);
        Room room = facilities.lockRoom(bed.getRoomId());
        if (room == null || room.getTypeStatus() != 1 || !room.getId().equals(form.getRoomId())
            || room.getPrice().compareTo(form.getBedFee()) != 0)
        {
            throw new ServiceException("新床位归属、房型或床位费已变化，请刷新后重新选择。");
        }

        Change change = change(stay, "MOVE", operator);
        change.setNewBedNumber(bed.getBedNumber());
        change.setNewBedFee(room.getPrice());
        requireOne(mapper.archive(id, target, change));
        requireOne(mapper.move(id, target, change));
        requireOne(mapper.updateFees(id, change));
        requireOne(mapper.relocate(stay, target, change));
        requireOne(mapper.release(stay.getBedId(), operator));
        return 1;
    }

    @Transactional(rollbackFor = Exception.class)
    public int checkout(Long id, AbstractStayChange.Checkout form, String operator)
    {
        if (!form.isConfirmed())
        {
            throw new ServiceException(AbstractStayChange.Checkout.CONFIRMATION_REQUIRED);
        }
        StayTimeline stay = lock(id, form);
        Review review = pending(stay, true);
        if (!review.getAlerts().isEmpty() || !review.getOrders().isEmpty())
        {
            throw new ServiceException("还有未结订单或报警，请先处理并重新核对。");
        }
        List<String> versions = review.getTasks().stream().map(Pending::getTaskVersion).collect(Collectors.toList());
        if (!versions.equals(form.getTaskVersions()))
        {
            throw new ServiceException("护理任务已变化，请重新核对待执行任务。");
        }

        Change change = change(stay, "CHECKOUT", operator);
        change.setCancelledTasks(versions.size());
        requireOne(mapper.archive(id, null, change));
        if (cancelOpenCare(id, change.getChangedAt()) != versions.size())
        {
            throw conflict();
        }
        if (!CONTRACT_TERMINATED.equals(stay.getStayState()))
        {
            requireOne(mapper.terminate(id, change));
        }
        requireOne(mapper.close(id, change));
        requireOne(mapper.relocate(stay, null, change));
        requireOne(mapper.release(stay.getBedId(), operator));
        return 1;
    }

    private int cancelOpenCare(Long id, LocalDateTime now)
    {
        // 交班取消条件依赖任务仍为待执行，需先取消交班再作废任务。
        care.stopTransfers(id, now);
        return care.voidOpen(id);
    }

    private Review pending(StayTimeline stay, boolean lock)
    {
        Long id = stay.getCheckInId();
        return new Review(stay.getVersion(), mapper.tasks(id, lock), mapper.orders(id, lock), mapper.alerts(stay, lock));
    }

    private StayTimeline lock(Long id, AbstractStayChange form)
    {
        // 与排期及任务办理先锁同一行。等锁后重新读取合同、床位、计费和变更版本。
        if (care.lockStay(id) == null)
        {
            throw conflict();
        }
        StayTimeline stay = current(id, true);
        requireOpen(stay);
        if (!Integer.valueOf(stay.getVersion()).equals(form.getVersion()))
        {
            throw conflict();
        }
        return stay;
    }

    private StayTimeline current(Long id, boolean lock)
    {
        StayTimeline stay = mapper.current(id, lock);
        if (stay == null)
        {
            throw new ServiceException(STAY_OR_CONFIG_MISSING);
        }
        Integer version = mapper.revision(id, lock);
        stay.setVersion(version == null ? 0 : version);
        return stay;
    }

    private void requireOpen(StayTimeline stay)
    {
        if (STAY_CLOSED.equals(stay.getStayState()))
        {
            throw conflict();
        }
        if (STAY_NEEDS_REVIEW.equals(stay.getStayState()))
        {
            throw new ServiceException("入住与床位或合同资料不一致，请联系管理员核对。");
        }
    }

    private Change change(StayTimeline stay, String type, String operator)
    {
        Change change = new Change();
        change.setActionType(type);
        change.setOperatorName(operator);
        change.setRevision(stay.getVersion() + 1);
        change.setChangedAt(LocalDateTime.now(ZoneId.of("Asia/Shanghai")).withNano(0));
        return change;
    }

    private void requireOne(int affected)
    {
        if (affected != 1)
        {
            throw conflict();
        }
    }

    private ServiceException conflict()
    {
        return new ServiceException("入住资料已变化，请刷新后重新核对。");
    }
}
