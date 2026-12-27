package com.zzyl.nursing.booking.mapper;

import java.time.LocalDateTime;
import org.apache.ibatis.annotations.Param;

/**
 * 锁定会员和有效入住记录，供探访预约和护理下单核对家属关系。
 *
 * @author zzyl
 */
public interface BookingMemberMapper
{
    /**
     * 锁定会员记录，串行处理同一会员的预约、取消或重复下单。
     *
     * @param member 当前登录的会员编号
     * @return 锁定的会员编号，会员不存在时返回 {@code null}
     */
    Long lock(@Param("member") Long member);

    /**
     * 核对家属绑定与合同预留手机号，锁定覆盖计划时刻的有效入住记录。
     *
     * @param member 发起预约或订单的会员编号
     * @param link 会员与长者的绑定编号
     * @param elder 探访或接受服务的长者编号
     * @param now 核对当前入住与合同是否生效的时刻
     * @param planned 计划探访或提供服务的时刻
     * @return 匹配的入住编号，绑定或有效期不符合要求时返回 {@code null}
     */
    Long lockStay(@Param("member") Long member, @Param("link") Long link,
                  @Param("elder") Long elder, @Param("now") LocalDateTime now,
                  @Param("planned") LocalDateTime planned);
}
