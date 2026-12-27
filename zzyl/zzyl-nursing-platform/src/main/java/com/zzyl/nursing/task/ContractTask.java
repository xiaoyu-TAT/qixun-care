package com.zzyl.nursing.task;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import com.zzyl.nursing.service.IContractService;

@Component("contractTask")
public class ContractTask
{
    private static final Logger log = LoggerFactory.getLogger(ContractTask.class);
    private final IContractService service;

    public ContractTask(IContractService service)
    {
        this.service = service;
    }

    public void updateContractStatusTask()
    {
        int count = service.updateContractStatus();
        if (count > 0) log.info("合同状态更新完成，本次生效 {} 份", count);
    }
}
