package com.zzyl.nursing.archive;

import com.github.pagehelper.PageHelper;
import com.zzyl.common.constant.Constants;
import com.zzyl.common.constant.HttpStatus;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.common.utils.SecurityUtils;
import com.zzyl.nursing.archive.mapper.ArchiveMapper;
import com.zzyl.nursing.booking.BookingPage;
import com.zzyl.nursing.insights.metrics.HealthMetrics;
import com.zzyl.nursing.insights.metrics.MetricWindow;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 按入住记录和员工权限确定档案各栏目的可见范围。
 *
 * @author zzyl
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ArchiveService
{
    private static final String ACTIVE_STAY = "ACTIVE";

    private final ArchiveMapper archive;
    private final HealthMetrics health;

    public List<ArchiveMapper.Stay> search(String name, String scope, BookingPage page)
    {
        if (!canReadHistory())
        {
            if (scope != null && !ACTIVE_STAY.equals(scope))
            {
                throw historyDenied();
            }
            scope = ACTIVE_STAY;
        }
        startPage(page);
        return archive.search(name == null ? null : name.strip(), scope);
    }

    public List<ArchiveMapper.Stay> stays(Long id, String scope, BookingPage page)
    {
        requireVisible(id);
        startPage(page);
        return archive.stays(id, scope);
    }

    public ArchiveMapper.Profile profile(Long id)
    {
        var profile = archive.profile(id);
        if (profile == null)
        {
            throw missing();
        }
        return profile;
    }

    public ArchiveMapper.Agreement contract(Long id)
    {
        requireVisible(id);
        return archive.contract(id);
    }

    public List<ArchiveMapper.Change> changes(Long id, BookingPage page)
    {
        requireVisible(id);
        startPage(page);
        return archive.changes(id);
    }

    public List<ArchiveMapper.Task> care(Long id, BookingPage page)
    {
        requireVisible(id);
        Long user = SecurityUtils.getUserId();
        boolean manager = SecurityUtils.hasPermi("nursing:care:manage");
        startPage(page);
        return archive.care(id, user, manager, MetricWindow.now());
    }

    public List<ArchiveMapper.Transfer> transfers(Long id, BookingPage page)
    {
        requireVisible(id);
        Long user = SecurityUtils.getUserId();
        boolean manager = SecurityUtils.hasPermi("nursing:care:manage");
        startPage(page);
        return archive.transfers(id, user, manager, MetricWindow.now());
    }

    public HealthMetrics.Report watch(Long id, int days)
    {
        if (!ACTIVE_STAY.equals(requireVisible(id)))
        {
            throw new ServiceException("仅可查看当前在住的手表趋势，请重新选择入住记录。", HttpStatus.FORBIDDEN);
        }
        return health.report(SecurityUtils.getUserId(), SecurityUtils.hasPermi("nursing:care:manage"),
                             id, new MetricWindow(days, MetricWindow.now()));
    }

    public List<ArchiveMapper.Alert> alerts(Long id, boolean personal, BookingPage page)
    {
        requireVisible(id);
        Long user = SecurityUtils.getUserId();
        startPage(page);
        return archive.alerts(id, user, personal);
    }

    public List<ArchiveMapper.Assessment> assessments(Long id, BookingPage page)
    {
        requireVisible(id);
        startPage(page);
        return archive.assessments(id);
    }

    public List<ArchiveMapper.Order> orders(Long id, BookingPage page)
    {
        requireVisible(id);
        startPage(page);
        return archive.orders(id, MetricWindow.now());
    }

    /**
     * 仅有入住列表权限时沿用原列表的在住范围。直接按编号读其他栏目也要核对。
     *
     * @param id 入住编号
     * @return 当前用户可查看的入住记录状态
     * @throws ServiceException 入住记录不存在或当前用户无权查看历史记录
     */
    private String requireVisible(Long id)
    {
        String state = archive.stayState(id);
        if (state == null)
        {
            throw missing();
        }
        if (!ACTIVE_STAY.equals(state) && !canReadHistory())
        {
            throw historyDenied();
        }
        return state;
    }

    private static ServiceException historyDenied()
    {
        return new ServiceException("你只能查看当前在住记录，如需查看其他入住记录请联系管理员授权。", HttpStatus.FORBIDDEN);
    }

    private static boolean canReadHistory()
    {
        var permissions = SecurityUtils.getLoginUser().getPermissions();
        return permissions.contains(Constants.ALL_PERMISSION) || permissions.contains("nursing:checkIn:query");
    }

    private static ServiceException missing()
    {
        return new ServiceException("未找到该次入住，请重新查找长者。", HttpStatus.NOT_FOUND);
    }

    private static void startPage(BookingPage page)
    {
        PageHelper.startPage(page.getPageNum(), page.getPageSize());
    }
}
