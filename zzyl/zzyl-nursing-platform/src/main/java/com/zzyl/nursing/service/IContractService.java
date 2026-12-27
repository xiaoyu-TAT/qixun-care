package com.zzyl.nursing.service;

/**
 * 按入住和签约期限更新合同状态。
 *
 * @author zzyl
 */
public interface IContractService
{
    /**
     * 标记到期合同并激活已到生效时间且入住资料一致的合同。
     *
     * @return 本次从未生效转为生效中的合同数。
     */
    int updateContractStatus();
}
