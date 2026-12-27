package com.zzyl.nursing.mapper;

import java.time.LocalDateTime;
import org.apache.ibatis.annotations.Param;

/**
 * 根据合同期限和入住状态维护合同生效、过期状态。
 *
 * @author zzyl
 */
public interface ContractMapper
{
    /**
     * 将已进入合同期且入住和床位仍有效的未生效合同转为生效中。
     *
     * @param now 核对合同与入住期限的时间
     * @return 本次生效的合同数量
     */
    int activateDueContracts(@Param("now") LocalDateTime now);

    /**
     * 将超过截止时间的未生效或生效中合同标记为过期，保留床位和人工终止状态。
     *
     * @param now 判断合同是否过期的时间
     * @return 本次标记过期的合同数量
     */
    int expireContracts(@Param("now") LocalDateTime now);
}
