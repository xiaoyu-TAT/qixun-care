package com.zzyl.framework.web.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.TimerTask;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import com.zzyl.common.constant.CacheConstants;
import com.zzyl.common.constant.Constants;
import com.zzyl.common.core.domain.entity.SysUser;
import com.zzyl.common.core.redis.RedisCache;
import com.zzyl.common.enums.UserStatus;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.common.exception.user.UserException;
import com.zzyl.common.exception.user.UserPasswordNotMatchException;
import com.zzyl.common.exception.user.UserPasswordRetryLimitExceedException;
import com.zzyl.common.utils.spring.SpringUtils;
import com.zzyl.framework.security.context.AuthenticationContextHolder;
import com.zzyl.framework.web.exception.GlobalExceptionHandler;
import com.zzyl.system.domain.SysLogininfor;
import com.zzyl.system.service.ISysConfigService;
import com.zzyl.system.service.ISysLogininforService;
import com.zzyl.system.service.ISysMenuService;
import com.zzyl.system.service.ISysUserService;
import com.zzyl.web.controller.system.SysLoginController;

@SpringJUnitWebConfig(AdminLoginFailureTest.Config.class)
class AdminLoginFailureTest
{
    @TestConfiguration
    @Import({ SysLoginController.class, UserDetailsServiceImpl.class })
    @MockBean({ ISysMenuService.class, SysPermissionService.class })
    static class Config
    {
        @Bean
        SysLoginService loginService()
        {
            // 同步执行真实的登录记录任务，避免初始化全局异步线程池。
            return new SysLoginService()
            {
                @Override
                void submitLoginRecord(TimerTask task)
                {
                    task.run();
                }
            };
        }

        @Bean
        ResourceBundleMessageSource messageSource()
        {
            var messages = new ResourceBundleMessageSource();
            messages.setBasename("i18n/messages");
            messages.setDefaultEncoding("UTF-8");
            return messages;
        }

        @Bean
        AuthenticationManager authenticationManager(UserDetailsServiceImpl details)
        {
            var provider = new DaoAuthenticationProvider();
            provider.setUserDetailsService(details);
            return new ProviderManager(provider);
        }
    }

    @Autowired
    private SysLoginController controller;
    @MockBean
    private ISysUserService users;
    @MockBean
    private SysPasswordService passwords;
    @MockBean
    private TokenService tokens;
    @MockBean
    private ISysConfigService config;
    @MockBean
    private RedisCache redis;
    @MockBean
    private ISysLogininforService records;
    private ConfigurableListableBeanFactory previousFactory;

    @BeforeEach
    void bindLocalMessagesAndRecords(@Autowired ConfigurableListableBeanFactory factory)
    {
        previousFactory = (ConfigurableListableBeanFactory) ReflectionTestUtils.getField(SpringUtils.class, "beanFactory");
        new SpringUtils().postProcessBeanFactory(factory);
    }

    @AfterEach
    void restorePreviousFactory()
    {
        new SpringUtils().postProcessBeanFactory(previousFactory);
    }

    @Test
    void dependencyFailureIsHiddenInResponseAndLoginRecord() throws Exception
    {
        when(users.selectUserByUserName("test-admin")).thenThrow(new IllegalStateException("合成依赖异常原文"));
        assertFailure("服务暂时不可用，请稍后重试。若问题持续，请联系管理员。");
    }

    @Test
    void unrelatedServiceExceptionIsNotTreatedAsAnAccountError() throws Exception
    {
        when(users.selectUserByUserName("test-admin")).thenThrow(new ServiceException("合成服务异常原文", 409));
        assertFailure("服务暂时不可用，请稍后重试。若问题持续，请联系管理员。");
    }

    @Test
    void unrelatedMessageKeyCannotBecomeAnAccountError() throws Exception
    {
        when(users.selectUserByUserName("test-admin")).thenThrow(new UserException("user.login.success", null));
        assertFailure("服务暂时不可用，请稍后重试。若问题持续，请联系管理员。");
    }

    @Test
    void missingUserAndWrongPasswordHaveTheSameMessage() throws Exception
    {
        assertFailure("账号或密码错误，请核对后重试。", "用户不存在/密码错误");
    }

    @Test
    void badCredentialsFromSpringUseTheSameMessage() throws Exception
    {
        when(users.selectUserByUserName("test-admin")).thenThrow(new UsernameNotFoundException("合成认证异常原文"));
        assertFailure("账号或密码错误，请核对后重试。", "用户不存在/密码错误");
    }

    @Test
    void passwordMismatchKeepsLocalMessage() throws Exception
    {
        var user = existingUser();
        doThrow(new UserPasswordNotMatchException()).when(passwords).validate(user);
        assertFailure("账号或密码错误，请核对后重试。", "用户不存在/密码错误");
    }

    @Test
    void accountLockKeepsConfiguredLimitAndDuration() throws Exception
    {
        var user = existingUser();
        doThrow(new UserPasswordRetryLimitExceedException(4, 12)).when(passwords).validate(user);
        assertFailure("密码输入错误4次，帐户锁定12分钟");
    }

    @Test
    void deletedAccountKeepsLocalMessage() throws Exception
    {
        existingUser().setDelFlag(UserStatus.DELETED.getCode());
        assertFailure("对不起，您的账号已被删除");
    }

    @Test
    void disabledAccountKeepsLocalMessage() throws Exception
    {
        existingUser().setStatus(UserStatus.DISABLE.getCode());
        assertFailure("用户已封禁，请联系管理员");
    }

    @Test
    void absentCaptchaIsAnInputError() throws Exception
    {
        when(config.selectCaptchaEnabled()).thenReturn(true);
        when(redis.getCacheObject(CacheConstants.CAPTCHA_CODE_KEY + "sample")).thenReturn("abc");
        assertFailure("验证码错误，请重新输入。", "验证码错误");
        verifyNoInteractions(users, passwords);
    }

    @Test
    void expiredCaptchaRequestsRefresh() throws Exception
    {
        when(config.selectCaptchaEnabled()).thenReturn(true);
        assertFailure("验证码已失效，请刷新验证码后重试。", "验证码已失效");
        verifyNoInteractions(users, passwords);
    }

    private SysUser existingUser()
    {
        var user = new SysUser(11L);
        when(users.selectUserByUserName("test-admin")).thenReturn(user);
        return user;
    }

    private void assertFailure(String expected) throws Exception
    {
        assertFailure(expected, expected);
    }

    private void assertFailure(String expected, String recorded) throws Exception
    {
        var mvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new GlobalExceptionHandler()).build();
        var response = mvc.perform(post("/login").contentType(MediaType.APPLICATION_JSON).accept(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"test-admin\",\"password\":\"test-only\",\"uuid\":\"sample\"}"));
        var record = ArgumentCaptor.forClass(SysLogininfor.class);
        verify(records).insertLogininfor(record.capture());
        assertEquals(Constants.FAIL, record.getValue().getStatus());
        assertEquals(recorded, record.getValue().getMsg());
        response.andExpect(status().isOk()).andExpect(jsonPath("$.code").value(500))
                .andExpect(jsonPath("$.msg").value(expected)).andExpect(jsonPath("$.token").doesNotExist());
        if (config.selectCaptchaEnabled())
        {
            response.andExpect(jsonPath("$.captchaEnabled").value(true));
        }
        else
        {
            response.andExpect(jsonPath("$.captchaEnabled").doesNotExist());
        }
        assertNull(AuthenticationContextHolder.getContext());
        verifyNoInteractions(tokens);
    }
}
