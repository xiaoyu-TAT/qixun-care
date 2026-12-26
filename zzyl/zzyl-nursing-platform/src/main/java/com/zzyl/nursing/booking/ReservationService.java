package com.zzyl.nursing.booking;

import com.github.pagehelper.PageHelper;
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

@Service
@RequiredArgsConstructor
public class ReservationService
{
    private final BookingMemberMapper members;
    private final BookingReservationMapper reservations;

    @Transactional
    public void reserve(Long member, ReservationForm form)
    {
        // 与取消共用会员锁，串行核对同一人的当日计数、重复预约及名额。
        if (members.lock(member) == null) throw new ServiceException("请重新登录后预约。", 401);
        Long stay = null;
        if (form.getType() == 1)
        {
            stay = members.lockStay(member, form.getLinkId(), form.getElderId(), LocalDateTime.now(SHANGHAI), form.getTime());
            if (stay == null) throw new ServiceException("请核对家属绑定，并在本次入住和合同有效期内预约探访。", 403);
        }
        else if (form.getVisitor() == null || form.getVisitor().isBlank())
            throw new ServiceException("请填写参观预约的家人姓名。", 400);

        Long slot = reservations.lockSlot(form.getType(), form.getTime());
        if (slot == null) throw new ServiceException("该时段未开放，请重新选择。");
        LocalDateTime now = LocalDateTime.now(SHANGHAI);
        LocalDateTime today = now.toLocalDate().atStartOfDay();
        if (reservations.cancellations(member, today, today.plusDays(1)) >= 3)
            throw new ServiceException("今天已取消 3 次预约，请明天再约。");
        if (reservations.occupied(member, slot))
            throw new ServiceException("你已预约该时段，请在我的预约中查看。");
        if (reservations.take(slot, now) != 1)
            throw new ServiceException("该时段已满、暂停或已开始，请选择其他时段。");
        if (reservations.add(form, member, slot, stay, form.getMobile().substring(7)) != 1)
            throw new ServiceException("预约保存失败，请稍后重试。");
    }

    public List<ReservationView> list(ReservationQuery query, Long member, LocalDate date)
    {
        LocalDateTime now = LocalDateTime.now(SHANGHAI);
        LocalDateTime start = date == null ? null : date.atStartOfDay();
        LocalDateTime end = start == null ? null : start.plusDays(1);
        PageHelper.startPage(query.getPageNum(), query.getPageSize());
        return reservations.list(query, member, start, end, now);
    }

    @Transactional
    public void cancel(Long member, Long id)
    {
        if (members.lock(member) == null) throw new ServiceException("请重新登录后取消预约。", 401);
        Long slot = reservations.lockOwned(member, id);
        if (slot == null) throw new ServiceException("请返回我的预约，选择本人提交的预约。", 403);
        if (reservations.cancel(member, id, LocalDateTime.now(SHANGHAI)) != 1)
            throw new ServiceException("预约已开始或状态已变更，请刷新列表查看。");
        if (reservations.release(slot) != 1)
            throw new ServiceException("预约名额异常，请联系管理员核对。");
    }

    public void complete(Long id, Long user)
    {
        if (reservations.complete(id, user, LocalDateTime.now(SHANGHAI)) != 1)
            throw new ServiceException("请刷新列表，核对在住信息及当前到访时段后再确认。");
    }
}
