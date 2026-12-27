package com.zzyl.transaction;

import java.io.IOException;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionAttribute;
import com.zzyl.generator.service.GenTableServiceImpl;
import com.zzyl.system.service.impl.SysDictTypeServiceImpl;
import com.zzyl.system.service.impl.SysRoleServiceImpl;
import com.zzyl.system.service.impl.SysUserServiceImpl;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 直接核对 Spring 对多表写操作的回滚决策，无需启动数据库。
 *
 * @author zzyl
 */
class ServiceRollbackTest
{
    @ParameterizedTest
    @MethodSource("writeMethods")
    void rollsBackCheckedExceptions(Method method)
    {
        TransactionAttribute transaction = new AnnotationTransactionAttributeSource()
                .getTransactionAttribute(method, method.getDeclaringClass());
        assertNotNull(transaction);
        assertTrue(transaction.rollbackOn(new IOException()));
        assertTrue(transaction.rollbackOn(new IllegalStateException()));
    }

    static Stream<Method> writeMethods()
    {
        return Stream.of(
                methods(SysDictTypeServiceImpl.class, "updateDictType"),
                methods(SysRoleServiceImpl.class, "insertRole", "updateRole", "authDataScope",
                        "deleteRoleById", "deleteRoleByIds"),
                methods(SysUserServiceImpl.class, "insertUser", "updateUser", "insertUserAuth",
                        "deleteUserById", "deleteUserByIds"),
                methods(GenTableServiceImpl.class, "updateGenTable", "deleteGenTableByIds",
                        "importGenTable", "synchDb"))
                .flatMap(stream -> stream);
    }

    private static Stream<Method> methods(Class<?> service, String... names)
    {
        return Arrays.stream(names).map(name -> Arrays.stream(service.getDeclaredMethods())
                .filter(method -> method.getName().equals(name)).findFirst().orElseThrow());
    }
}
