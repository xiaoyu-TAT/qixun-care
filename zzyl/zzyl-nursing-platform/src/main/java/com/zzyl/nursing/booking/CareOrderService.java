package com.zzyl.nursing.booking;

import com.github.pagehelper.PageHelper;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.booking.mapper.BookingMemberMapper;
import com.zzyl.nursing.booking.mapper.BookingOrderMapper;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.zzyl.nursing.booking.VisitSlotService.SHANGHAI;

@Service
@RequiredArgsConstructor
public class CareOrderService
{
    private final BookingMemberMapper members;
    private final BookingOrderMapper orders;

    @Transactional
    public CareOrder quote(Long member, OrderForm form)
    {
        return check(member, form);
    }

    @Transactional
    public Long submit(Long member, OrderForm.Submit form)
    {
        // 串行处理同一会员的重试。已提交的订单以原快照为准，不随项目改价而重建。
        if (members.lock(member) == null) throw new ServiceException("请重新登录后提交订单。", 401);
        CareOrder previous = orders.previous(member, form.getRequestId());
        if (previous != null)
        {
            if (previous.matches(form)) return previous.getId();
            throw new ServiceException("本次请求已用于其他订单，请返回详情重新确认。", 409);
        }
        CareOrder current = check(member, form);
        if (!current.matches(form)) throw new ServiceException("护理项目或费用已变更，请返回详情重新确认。", 409);
        if (orders.insert(member, form.getRequestId(), current, LocalDateTime.now(SHANGHAI)) != 1)
            throw new ServiceException("订单保存失败，请稍后重试。");
        return current.getId();
    }

    private CareOrder check(Long member, OrderForm form)
    {
        LocalDateTime time = form.getServiceTime();
        LocalDateTime now = LocalDateTime.now(SHANGHAI);
        if (time.getSecond() != 0 || time.getNano() != 0 || !time.isAfter(now))
            throw new ServiceException("请选择之后的服务时间，精确到分钟。", 400);
        Long stay = members.lockStay(member, form.getLinkId(), form.getElderId(), now, time);
        if (stay == null) throw new ServiceException("请核对家人绑定和入住有效期后重试。", 403);
        CareOrder order = orders.project(form.getProjectId(), form.getElderId());
        if (order == null) throw new ServiceException("护理项目已下架或未定价，请重新选择。", 409);
        if (orders.pending(stay, form.getProjectId(), time) != null)
            throw new ServiceException("该家人已有同一时间的此项服务，请先核对订单。", 409);
        order.setLinkId(form.getLinkId());
        order.setCheckInId(stay);
        order.setServiceTime(time);
        return order;
    }

    public List<OrderView> memberList(Long member, OrderQuery query)
    {
        PageHelper.startPage(query.getPageNum(), query.getPageSize());
        return orders.memberList(member, query, LocalDateTime.now(SHANGHAI));
    }

    public OrderView memberOrder(Long member, Long id)
    {
        OrderView order = orders.memberOrder(member, id, LocalDateTime.now(SHANGHAI));
        if (order == null) throw new ServiceException("请返回我的订单，选择本人提交的订单。", 403);
        return order;
    }

    public void cancelOwn(Long member, Long id)
    {
        if (orders.cancelOwn(member, id, LocalDateTime.now(SHANGHAI)) != 1)
            throw new ServiceException("只能取消本人的待服务订单，请刷新列表核对。", 409);
    }

    public void review(Long member, Long id, int rating, String note)
    {
        if (orders.review(member, id, rating, note, LocalDateTime.now(SHANGHAI)) != 1)
            throw new ServiceException("每笔已完成订单仅可评价一次，请刷新本人订单并核对家属关联。", 409);
    }

    public List<OrderView> staffList(OrderQuery query, LocalDate date, Long user)
    {
        LocalDateTime start = date == null ? null : date.atStartOfDay();
        LocalDateTime end = start == null ? null : start.plusDays(1);
        PageHelper.startPage(query.getPageNum(), query.getPageSize());
        return orders.staffList(query, start, end, user, LocalDateTime.now(SHANGHAI));
    }

    public void start(Long id, Long user)
    {
        if (orders.start(id, user, LocalDateTime.now(SHANGHAI)) != 1)
            throw new ServiceException("无法开始服务，请刷新订单并核对期望时间、家属授权和入住状态。", 409);
    }

    public void abort(Long id, Long user, String reason)
    {
        // 解绑或退住后仍需能如实登记服务中止，不再生成账单。
        if (orders.abort(id, user, reason, LocalDateTime.now(SHANGHAI)) != 1)
            throw new ServiceException("只能中止进行中的服务，请刷新订单后核对。", 409);
    }

    @Transactional
    public void complete(Long id, Long user, String note)
    {
        LocalDateTime now = LocalDateTime.now(SHANGHAI);
        if (orders.complete(id, user, note, now) != 1)
            throw new ServiceException("仅开始服务的员工可完成，请刷新订单并核对家属授权和入住状态。", 409);
        // 与完成状态共用事务，账单金额直接取该笔订单，项目调价不追溯。
        if (orders.createBill(id, now) != 1)
            throw new ServiceException("账单生成失败，完成记录未保存，请稍后重试。");
    }

    public void cancelPending(Long id, Long user)
    {
        if (orders.cancelPending(id, user, LocalDateTime.now(SHANGHAI)) != 1)
            throw new ServiceException("仅能取消待服务订单，请刷新后再核对。", 409);
    }

    public List<BillView> bills(Long member, BillQuery query)
    {
        LocalDateTime start = query.getMonth() == null ? null : YearMonth.parse(query.getMonth()).atDay(1).atStartOfDay();
        LocalDateTime end = start == null ? null : start.plusMonths(1);
        PageHelper.startPage(query.getPageNum(), query.getPageSize());
        return orders.bills(member, query, start, end, LocalDateTime.now(SHANGHAI));
    }

    public BillView bill(Long member, Long id)
    {
        BillView bill = orders.bill(member, id, LocalDateTime.now(SHANGHAI));
        if (bill == null) throw new ServiceException("请返回我的账单，选择本人的服务账单。", 403);
        return bill;
    }

    public void confirmBill(Long member, Long id)
    {
        if (orders.confirmBill(member, id, LocalDateTime.now(SHANGHAI)) != 1)
            throw new ServiceException("仅能确认本人的待核对账单，请刷新后查看。", 409);
    }
}
