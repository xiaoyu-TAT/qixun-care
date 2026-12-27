package com.zzyl.nursing.care;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionAttribute;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 按 Spring 实际解析的事务属性核对护理写入的回滚规则和查询的只读边界。
 *
 * @author zzyl
 */
class CareTransactionTest
{
    private final AnnotationTransactionAttributeSource transactions = new AnnotationTransactionAttributeSource();

    @Test
    void generationRollsBackOnCheckedExceptions() throws NoSuchMethodException
    {
        var generation = transaction(CarePlanner.class, "generate", Long.class, LocalDateTime.class);
        assertFalse(generation.isReadOnly());
        assertTrue(generation.rollbackOn(new Exception()));
    }

    @Test
    void executionRollsBackOnCheckedExceptions() throws NoSuchMethodException
    {
        var execution = transaction(CareOperations.class, "execute", Long.class, Long.class,
            CareRequest.Execution.class, LocalDateTime.class);
        assertFalse(execution.isReadOnly());
        assertTrue(execution.rollbackOn(new Exception()));
    }

    @Test
    void taskAndTransferQueriesRemainReadOnly() throws NoSuchMethodException
    {
        assertTrue(transaction(CareOperations.class, "list", CareQuery.class, Long.class,
            boolean.class, LocalDateTime.class).isReadOnly());
        assertTrue(transaction(CareOperations.class, "history", Long.class, Long.class,
            boolean.class, LocalDateTime.class).isReadOnly());
    }

    private TransactionAttribute transaction(Class<?> type, String method, Class<?>... parameters)
        throws NoSuchMethodException
    {
        var attribute = transactions.getTransactionAttribute(type.getMethod(method, parameters), type);
        assertNotNull(attribute, method);
        return attribute;
    }
}
