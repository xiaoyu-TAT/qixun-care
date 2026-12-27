package com.zzyl.nursing.care.mapper;

import com.zzyl.nursing.care.CareRotation.Staff;
import java.util.List;
import java.util.Set;
import lombok.Value;
import org.apache.ibatis.annotations.Param;

/**
 * 护理周排班数据访问接口。
 *
 * @author zzyl
 */
public interface CareRotationMapper
{
    @Value
    class Slot
    {
        Long shiftNo;
        Long baseUserId;
        int dayNo;
        Long userId;
    }

    /**
     * 锁定护理工作台菜单行，确保排班为空时也能串行保存。
     *
     * @return 锁定的菜单编号，未找到启用的菜单时返回 {@code null}
     */
    Long lockMenu();

    /**
     * 按班次、原岗负责人和星期的顺序查询周排班明细。
     *
     * @param lock 是否锁定查询到的排班记录
     * @return 各原岗的每日值班明细
     */
    List<Slot> slots(@Param("lock") boolean lock);

    /**
     * 查询符合排班条件的护理员，指定编号时锁定匹配的员工记录。
     *
     * @param ids 待核验的员工编号集合，传入 {@code null} 时查询全部可选护理员
     * @return 符合条件的护理员列表
     */
    List<Staff> staff(@Param("ids") Set<Long> ids);

    /**
     * 删除指定原岗负责人的周排班明细。
     *
     * @param bases 原岗负责人编号集合
     * @return 删除的明细条数
     */
    int clear(@Param("bases") Set<Long> bases);

    /**
     * 批量写入周排班明细并记录操作人。
     *
     * @param slots 各原岗的每日值班明细
     * @param operator 操作人编号
     * @return 写入的明细条数
     */
    int insert(@Param("slots") List<Slot> slots, @Param("operator") Long operator);
}
