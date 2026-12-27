package com.zzyl.nursing.service.impl;

import java.time.LocalDateTime;
import java.time.ZoneId;
import org.springframework.stereotype.Service;
import com.zzyl.nursing.mapper.ContractMapper;
import com.zzyl.nursing.service.IContractService;

/**
 * 按同一办理时点先标记到期合同，再激活符合入住条件的合同。
 *
 * @author zzyl
 */
@Service
public class ContractServiceImpl implements IContractService
{
    private final ContractMapper mapper;

    public ContractServiceImpl(ContractMapper mapper)
    {
        this.mapper = mapper;
    }

    @Override
    public int updateContractStatus()
    {
        LocalDateTime now = LocalDateTime.now(ZoneId.of("Asia/Shanghai")).withNano(0);
        mapper.expireContracts(now);
        return mapper.activateDueContracts(now);
    }
}
