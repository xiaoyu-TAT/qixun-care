package com.zzyl.nursing.service.impl;

import org.springframework.stereotype.Service;
import com.zzyl.nursing.mapper.ContractMapper;
import com.zzyl.nursing.service.IContractService;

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
        return mapper.activateDueContracts();
    }
}
