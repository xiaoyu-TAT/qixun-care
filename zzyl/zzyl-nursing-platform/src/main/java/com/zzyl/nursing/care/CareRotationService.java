package com.zzyl.nursing.care;

import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.care.CareRotation.Row;
import com.zzyl.nursing.care.mapper.CareRotationMapper;
import com.zzyl.nursing.care.mapper.CareRotationMapper.Slot;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 护理周排班查询与整体保存。
 *
 * @author zzyl
 */
@Service
@RequiredArgsConstructor
public class CareRotationService
{
    private static final int DAYS_PER_WEEK = 7;

    private final CareRotationMapper rotations;

    @Transactional(readOnly = true)
    public CareRotation.View detail()
    {
        List<Slot> slots = rotations.slots(false);
        List<Row> rows = new ArrayList<>();
        Row row = null;
        for (Slot slot : slots)
        {
            if (row == null || !row.getShiftNo().equals(slot.getShiftNo())
                    || !row.getBaseUserId().equals(slot.getBaseUserId()))
            {
                // 旧数据缺天时保留空位，不能把后一天的值班人提前。
                row = new Row(slot.getShiftNo(), slot.getBaseUserId(),
                    new ArrayList<>(Collections.nCopies(DAYS_PER_WEEK, null)));
                rows.add(row);
            }
            row.getDays().set(slot.getDayNo() - 1, slot.getUserId());
        }
        return new CareRotation.View(revision(slots), rotations.staff(null), rows);
    }

    @Transactional(rollbackFor = Exception.class)
    public void save(CareRotation form, Long operator)
    {
        if (rotations.lockMenu() == null)
        {
            throw new ServiceException("护理工作台未启用，请联系管理员检查菜单配置。");
        }
        List<Slot> current = rotations.slots(true);
        if (!revision(current).equals(form.getRevision()))
        {
            throw new ServiceException("周排班已发生变化，请刷新后重新编辑。");
        }

        List<Slot> next = validate(form.getRows());
        if (!current.isEmpty())
        {
            Set<Long> bases = current.stream().map(Slot::getBaseUserId).collect(Collectors.toSet());
            if (rotations.clear(bases) != current.size())
            {
                throw new IllegalStateException("清除的排班条数与原记录不符。");
            }
        }
        if (!next.isEmpty() && rotations.insert(next, operator) != next.size())
        {
            throw new IllegalStateException("写入的排班条数与提交记录不符。");
        }
    }

    private List<Slot> validate(List<Row> rows)
    {
        Set<Long> staff = new HashSet<>();
        for (Row row : rows)
        {
            if (!staff.add(row.getBaseUserId()))
            {
                throw new ServiceException("同一负责人只能设置一个原岗，请移除重复的排班行。");
            }
        }

        List<Slot> slots = new ArrayList<>();
        for (int i = 0; i < DAYS_PER_WEEK; i++)
        {
            Set<Long> today = new HashSet<>();
            for (Row row : rows)
            {
                Long user = row.getDays().get(i);
                if (!today.add(user))
                {
                    throw new ServiceException("同一护理员每天只能排一个岗位，请调整周" + "一二三四五六日".charAt(i) + "的排班。");
                }
                slots.add(new Slot(row.getShiftNo(), row.getBaseUserId(), i + 1, user));
            }
            staff.addAll(today);
        }
        if (!staff.isEmpty() && rotations.staff(staff).size() != staff.size())
        {
            throw new ServiceException("原岗负责人或值班人员已不可用，请刷新后重新选择有护理执行权限的员工。");
        }
        return slots;
    }

    /**
     * 按班次、原岗和星期的固定顺序计算版本，避免同一秒内的两次编辑互相覆盖。
     */
    private static String revision(List<Slot> slots)
    {
        StringBuilder content = new StringBuilder();
        for (Slot slot : slots)
        {
            content.append(slot.getShiftNo()).append(':').append(slot.getBaseUserId()).append(':')
                .append(slot.getDayNo()).append(':').append(slot.getUserId()).append(';');
        }
        try
        {
            byte[] bytes = content.toString().getBytes(StandardCharsets.UTF_8);
            return Base64.getUrlEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest(bytes));
        }
        catch (NoSuchAlgorithmException e)
        {
            throw new IllegalStateException(e);
        }
    }
}
