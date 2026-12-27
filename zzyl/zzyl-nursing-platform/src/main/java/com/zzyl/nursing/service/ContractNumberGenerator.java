package com.zzyl.nursing.service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.springframework.stereotype.Component;
import com.zzyl.common.exception.ServiceException;

/**
 * 单实例每秒从 0001 开始编号，数据库唯一索引处理实例重启或重复编号。
 *
 * @author zzyl
 */
@Component
public class ContractNumberGenerator
{
    private static final int MAX_CONTRACTS_PER_SECOND = 9999;
    private static final DateTimeFormatter SECOND = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private String second;
    private int sequence;

    public synchronized String next(LocalDateTime now)
    {
        String current = now.format(SECOND);
        if (!current.equals(second))
        {
            second = current;
            sequence = 0;
        }
        if (sequence >= MAX_CONTRACTS_PER_SECOND)
        {
            throw new ServiceException("本秒签约数量已达上限，请稍后重试");
        }
        return "HT" + current + String.format(Locale.ROOT, "%04d", ++sequence);
    }
}
