package com.zzyl.nursing.service;

public interface IContractService
{
    /** 返回本次从未生效转为生效中的合同数。 */
    int updateContractStatus();
}
