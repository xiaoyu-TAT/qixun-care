package com.zzyl.nursing.booking;

import com.github.pagehelper.PageHelper;
import com.zzyl.common.constant.HttpStatus;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.booking.mapper.BookingMemberMapper;
import com.zzyl.nursing.booking.mapper.BookingReservationMapper;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.zzyl.nursing.booking.VisitSlotService.SHANGHAI;

/**
 * 按会员和到访时段核对预约资格、占用或归还名额，并登记到访。
 *
 * @author zzyl
 */
@Service
@RequiredArgsConstructor
public class ReservationService
{
    private static final int DAILY_CANCELLATION_LIMIT = 3;
    private static final int MOBILE_TAIL_START = 7;

    private static final String REASON_SLOT_UNAVAILABLE = "UNAVAILABLE";
    private static final String REASON_CANCELLATION_LIMIT = "CANCEL_LIMIT";
    private static final String REASON_DUPLICATE_RESERVATION = "DUPLICATE";
    private static final String REASON_SLOT_FULL = "FULL";

    private static final String RESERVATION_LOGIN_REQUIRED = "请重新登录后预约。";
    private static final String VISIT_STAY_REQUIRED = "请核对家属绑定，并在本次入住和合同有效期内预约探访。";
    private static final String SLOT_NOT_OPEN = "该时段未开放，请选择其他时段。";
    private static final String CANCELLATION_LOGIN_REQUIRED = "请重新登录后取消预约。";
    private static final String RESERVATION_NOT_OWNED = "请返回我的预约，选择本人提交的预约。";

    private final BookingMemberMapper members;
    private final BookingReservationMapper reservations;

    /** 携带家属端用于区分预约冲突的原因码。 */
    static final class ConflictException extends RuntimeException
    {
        private static final long serialVersionUID = 1L;

        final String reason;

        ConflictException(String reason, String message)
        {
            super(message);
            this.reason = reason;
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void reserve(Long member, ReservationForm form)
    {
        // 与取消共用会员锁，串行核对同一人的当日计数、重复预约及名额。
        if (members.lock(member) == null)
        {
            throw new ServiceException(RESERVATION_LOGIN_REQUIRED, HttpStatus.UNAUTHORIZED);
        }
        Long stay = null;
        if (form.getType() == 1)
        {
            stay = members.lockStay(member, form.getLinkId(), form.getElderId(),
                LocalDateTime.now(SHANGHAI), form.getTime());
            if (stay == null)
            {
                throw new ServiceException(VISIT_STAY_REQUIRED, HttpStatus.FORBIDDEN);
            }
        }
        else if (form.getVisitor() == null || form.getVisitor().isBlank())
        {
            throw new ServiceException("请填写参观预约的家人姓名。", HttpStatus.BAD_REQUEST);
        }

        VisitSlot current = reservations.lockSlot(form.getType(), form.getTime());
        if (current == null)
        {
            throw new ConflictException(REASON_SLOT_UNAVAILABLE, SLOT_NOT_OPEN);
        }
        Long slot = current.getId();
        LocalDateTime now = LocalDateTime.now(SHANGHAI);
        LocalDateTime today = now.toLocalDate().atStartOfDay();
        if (reservations.cancellations(member, today, today.plusDays(1)) >= DAILY_CANCELLATION_LIMIT)
        {
            throw new ConflictException(REASON_CANCELLATION_LIMIT,
                "今天已取消 " + DAILY_CANCELLATION_LIMIT + " 次预约，请明天再约。");
        }
        if (reservations.occupied(member, slot))
        {
            throw new ConflictException(REASON_DUPLICATE_RESERVATION, "你已预约该时段，请在我的预约中查看。");
        }
        if (current.getEnabled() == 0 || !form.getTime().isAfter(now))
        {
            throw new ConflictException(REASON_SLOT_UNAVAILABLE, "该时段已暂停或已开始，请选择其他时段。");
        }
        if (current.getBooked() >= current.getCapacity())
        {
            throw new ConflictException(REASON_SLOT_FULL, "该时段已约满，请选择其他时段。");
        }
        if (reservations.take(slot, now) != 1)
        {
            throw new ConflictException(REASON_SLOT_UNAVAILABLE, "时段余量已变化，请选择其他时段。");
        }
        if (reservations.add(form, member, slot, stay, form.getMobile().substring(MOBILE_TAIL_START)) != 1)
        {
            throw new ServiceException("预约保存失败，请稍后重试。");
        }
    }

    public List<ReservationView> list(ReservationQuery query, Long member, LocalDate date)
    {
        LocalDateTime now = LocalDateTime.now(SHANGHAI);
        LocalDateTime start = date == null ? null : date.atStartOfDay();
        LocalDateTime end = start == null ? null : start.plusDays(1);
        PageHelper.startPage(query.getPageNum(), query.getPageSize());
        return reservations.list(query, member, start, end, now);
    }

    @Transactional(rollbackFor = Exception.class)
    public void cancel(Long member, Long id)
    {
        if (members.lock(member) == null)
        {
            throw new ServiceException(CANCELLATION_LOGIN_REQUIRED, HttpStatus.UNAUTHORIZED);
        }
        Long slot = reservations.lockOwned(member, id);
        if (slot == null)
        {
            throw new ServiceException(RESERVATION_NOT_OWNED, HttpStatus.FORBIDDEN);
        }
        if (reservations.cancel(member, id, LocalDateTime.now(SHANGHAI)) != 1)
        {
            throw new ServiceException("预约已开始或状态已变更，请刷新列表查看。");
        }
        if (reservations.release(slot) != 1)
        {
            throw new ServiceException("预约名额异常，请联系管理员核对。");
        }
    }

    public void complete(Long id, Long user)
    {
        if (reservations.complete(id, user, LocalDateTime.now(SHANGHAI)) != 1)
        {
            throw new ServiceException("请刷新列表，核对在住信息及当前到访时段后再确认。");
        }
    }
}
