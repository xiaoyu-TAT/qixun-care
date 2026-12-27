package com.zzyl.nursing.task;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import com.zzyl.nursing.service.IContractService;

/**
 * 定时更新合同状态，有新生效合同时记录生效份数。
 *
 * @author zzyl
 */
@Component("contractTask")
public class ContractTask
{
    private static final Logger log = LoggerFactory.getLogger(ContractTask.class);
    private static final String CONTRACT_ACTIVATION_LOG = "合同状态更新完成，本次生效 {} 份";
    private final IContractService service;

    public ContractTask(IContractService service)
    {
        this.service = service;
    }

    public void updateContractStatusTask()
    {
        int count = service.updateContractStatus();
        if (count > 0)
        {
            log.info(CONTRACT_ACTIVATION_LOG, count);
        }
    }
}
