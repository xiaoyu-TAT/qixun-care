package com.zzyl.nursing.iot;

import java.lang.reflect.Method;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionAttribute;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 核对设备写入和属性上报的事务回滚规则，无需连接数据库。
 *
 * @author zzyl
 */
class DeviceTransactionTest
{
    private final AnnotationTransactionAttributeSource transactions = new AnnotationTransactionAttributeSource();

    @Test
    void rollsBackDeviceWritesAndReportsOnCheckedExceptions()
    {
        assertAll(
            () -> assertRollback(DeviceService.class.getMethod("register", DeviceForm.class, String.class)),
            () -> assertRollback(DeviceService.class.getMethod("edit", DeviceForm.class, String.class)),
            () -> assertRollback(DeviceService.class.getMethod("remove", String.class)),
            () -> assertRollback(ReportService.class.getMethod("accept", DeviceReport.class))
        );
    }

    private void assertRollback(Method method)
    {
        TransactionAttribute transaction = transactions.getTransactionAttribute(method, method.getDeclaringClass());
        assertNotNull(transaction, method.getName());
        assertTrue(transaction.rollbackOn(new Exception()), method.getName());
    }
}
