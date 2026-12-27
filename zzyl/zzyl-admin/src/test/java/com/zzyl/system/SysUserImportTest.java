package com.zzyl.system;

import java.util.List;
import java.util.Set;
import javax.validation.ConstraintViolationException;
import javax.validation.Validator;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import com.zzyl.common.constant.HttpStatus;
import com.zzyl.common.core.domain.entity.SysUser;
import com.zzyl.common.core.domain.model.LoginUser;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.system.mapper.SysUserMapper;
import com.zzyl.system.service.ISysConfigService;
import com.zzyl.system.service.ISysDeptService;
import com.zzyl.system.service.impl.SysUserServiceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SysUserImportTest
{
    @Mock private SysUserMapper users;
    @Mock private ISysConfigService config;
    @Mock private ISysDeptService departments;
    @Mock private Validator validator;
    @InjectMocks private SysUserServiceImpl service;

    @AfterEach
    void clearLogin()
    {
        SecurityContextHolder.clearContext();
    }

    @Test
    void partialImportReportsInputPositionsWithoutAccountOrExceptionDetails()
    {
        SysUser added = user("合成新增");
        when(users.selectUserByUserName(added.getUserName())).thenReturn(null);
        when(config.selectConfigByKey("sys.user.initPassword")).thenReturn("合成初始值");
        when(users.selectUserByUserName("合成重复")).thenReturn(new SysUser(8L));
        when(users.selectUserByUserName("合成故障")).thenThrow(new IllegalStateException("合成数据库详情"));
        when(users.selectUserByUserName("合成未知")).thenThrow(new ServiceException("合成依赖详情"));
        List<SysUser> rows = List.of(user("合成故障"), added, user("合成重复"), user("合成未知"));
        Logger logger = (Logger) LoggerFactory.getLogger(SysUserServiceImpl.class);
        var events = new ListAppender<ILoggingEvent>();
        events.start();
        logger.addAppender(events);
        try
        {
            ServiceException error = assertThrows(ServiceException.class, () -> service.importUser(rows, false, "合成操作人"));
            verify(users).insertUser(added);
            assertThat(error.getMessage()).contains("成功 1 条", "失败 3 条", "第 1 条", "第 3 条", "第 4 条",
                    "账号已存在", "稍后重试").doesNotContain("合成", "格式不正确");
            assertThat(events.list).isNotEmpty().allSatisfy(event -> {
                assertThat(event.getFormattedMessage()).doesNotContain("合成");
                assertThat(event.getThrowableProxy()).isNull();
            });
        }
        finally
        {
            logger.detachAppender(events);
            events.stop();
        }
    }

    @Test
    void keepsActionableInputAndPermissionMessages()
    {
        SysUser invalid = user("合成格式");
        when(users.selectUserByUserName(invalid.getUserName())).thenReturn(null);
        when(validator.validate(invalid)).thenThrow(new ConstraintViolationException("合成校验详情", Set.of()));
        SysUser denied = user("合成部门");
        when(users.selectUserByUserName(denied.getUserName())).thenReturn(null);
        denied.setDeptId(9L);
        doThrow(new ServiceException("没有权限访问部门数据！")).when(departments).checkDeptDataScope(9L);
        when(users.selectUserByUserName("合成受保护")).thenReturn(new SysUser(1L));
        List<SysUser> rows = List.of(invalid, denied, user("合成受保护"));
        ServiceException error = assertThrows(ServiceException.class, () -> service.importUser(rows, true, "合成操作人"));
        assertThat(error.getMessage()).contains("格式", "权限", "超级管理员", "请").doesNotContain("合成");
    }

    @Test
    void expiredLoginPreservesItsCodeWithoutEchoingDetails()
    {
        SysUser row = user("合成账号");
        doThrow(new ServiceException("合成登录详情", HttpStatus.UNAUTHORIZED)).when(departments).checkDeptDataScope(null);
        ServiceException error = assertThrows(ServiceException.class, () -> service.importUser(List.of(row), true, "合成操作人"));
        assertThat(error.getCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(error.getMessage()).contains("重新登录").doesNotContain("合成");
    }

    @Test
    void successfulInsertAndUpdateKeepCountsAndOmitPersonalData()
    {
        var login = new LoginUser(1L, 1L, user("合成操作人"), Set.of());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(login, null));
        SysUser added = user("合成新增");
        SysUser changed = user("合成更新");
        when(users.selectUserByUserName(added.getUserName())).thenReturn(null);
        when(config.selectConfigByKey("sys.user.initPassword")).thenReturn("合成初始值");
        when(users.selectUserByUserName(changed.getUserName())).thenReturn(new SysUser(8L));
        String message = service.importUser(List.of(added, changed), true, "合成操作人");
        verify(users).insertUser(added);
        verify(users).updateUser(changed);
        assertThat(changed.getUserId()).isEqualTo(8L);
        assertThat(message).contains("全部导入成功", "共 2 条", "更新成功").doesNotContain("合成");
    }

    private SysUser user(String name)
    {
        SysUser user = new SysUser();
        user.setUserName(name);
        return user;
    }
}
