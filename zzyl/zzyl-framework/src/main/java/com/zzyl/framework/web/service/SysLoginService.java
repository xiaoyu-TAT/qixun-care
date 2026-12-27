package com.zzyl.framework.web.service;

import java.util.Set;
import java.util.TimerTask;
import javax.annotation.Resource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.InternalAuthenticationServiceException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import com.zzyl.common.constant.CacheConstants;
import com.zzyl.common.constant.Constants;
import com.zzyl.common.constant.UserConstants;
import com.zzyl.common.core.domain.entity.SysUser;
import com.zzyl.common.core.domain.model.LoginUser;
import com.zzyl.common.core.redis.RedisCache;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.common.exception.user.BlackListException;
import com.zzyl.common.exception.user.CaptchaException;
import com.zzyl.common.exception.user.CaptchaExpireException;
import com.zzyl.common.exception.user.UserException;
import com.zzyl.common.exception.user.UserNotExistsException;
import com.zzyl.common.exception.user.UserPasswordNotMatchException;
import com.zzyl.common.exception.user.UserPasswordRetryLimitExceedException;
import com.zzyl.common.utils.DateUtils;
import com.zzyl.common.utils.MessageUtils;
import com.zzyl.common.utils.StringUtils;
import com.zzyl.common.utils.ip.IpUtils;
import com.zzyl.framework.manager.AsyncManager;
import com.zzyl.framework.manager.factory.AsyncFactory;
import com.zzyl.framework.security.context.AuthenticationContextHolder;
import com.zzyl.system.service.ISysConfigService;
import com.zzyl.system.service.ISysUserService;

/**
 * 登录校验方法
 * 
 * @author ruoyi
 */
@Component
public class SysLoginService
{
    private static final Logger log = LoggerFactory.getLogger(SysLoginService.class);
    private static final Set<String> ACCOUNT_STATUS_KEYS = Set.of("user.password.delete", "user.blocked");

    @Autowired
    private TokenService tokenService;

    @Resource
    private AuthenticationManager authenticationManager;

    @Autowired
    private RedisCache redisCache;
    
    @Autowired
    private ISysUserService userService;

    @Autowired
    private ISysConfigService configService;

    /**
     * 登录验证
     * 
     * @param username 用户名
     * @param password 密码
     * @param code 验证码
     * @param uuid 唯一标识
     * @return 结果
     */
    public String login(String username, String password, String code, String uuid)
    {
        // 验证码校验
        validateCaptcha(username, code, uuid);
        // 登录前置校验
        loginPreCheck(username, password);
        // 用户验证
        Authentication authentication = null;
        try
        {
            UsernamePasswordAuthenticationToken authenticationToken = new UsernamePasswordAuthenticationToken(username, password);
            AuthenticationContextHolder.setContext(authenticationToken);
            // 该方法会去调用UserDetailsServiceImpl.loadUserByUsername
            authentication = authenticationManager.authenticate(authenticationToken);
        }
        catch (RuntimeException e)
        {
            RuntimeException failure = safeLoginFailure(e);
            recordLoginFailure(username, failure.getMessage());
            throw failure;
        }
        finally
        {
            AuthenticationContextHolder.clearContext();
        }
        submitLoginRecord(AsyncFactory.recordLogininfor(username, Constants.LOGIN_SUCCESS, MessageUtils.message("user.login.success")));
        LoginUser loginUser = (LoginUser) authentication.getPrincipal();
        recordLoginInfo(loginUser.getUserId());
        // 生成token
        return tokenService.createToken(loginUser);
    }

    private RuntimeException safeLoginFailure(RuntimeException exception)
    {
        // Spring 会用同一种认证异常包装密码校验失败和依赖故障，只还原已知的本地提示。
        Throwable reason = exception instanceof InternalAuthenticationServiceException && exception.getCause() != null
                ? exception.getCause() : exception;
        if (reason instanceof BadCredentialsException || reason instanceof UserPasswordNotMatchException
                || reason instanceof UserNotExistsException)
        {
            return new UserPasswordNotMatchException();
        }
        if (reason instanceof UserPasswordRetryLimitExceedException)
        {
            var retry = (UserPasswordRetryLimitExceedException) reason;
            return new ServiceException(MessageUtils.message("user.password.retry.limit.exceed", retry.getArgs()));
        }
        if (reason instanceof UserException)
        {
            String key = ((UserException) reason).getCode();
            if (key != null && ACCOUNT_STATUS_KEYS.contains(key))
            {
                return new ServiceException(MessageUtils.message(key));
            }
        }
        log.error("S 登录认证失败，异常类型={}", reason.getClass().getSimpleName());
        return new ServiceException("服务暂时不可用，请稍后重试。若问题持续，请联系管理员。");
    }

    private void recordLoginFailure(String username, String message)
    {
        submitLoginRecord(AsyncFactory.recordLogininfor(username, Constants.LOGIN_FAIL, message));
    }

    void submitLoginRecord(TimerTask task)
    {
        AsyncManager.me().execute(task);
    }

    /**
     * 校验验证码
     * 
     * @param username 用户名
     * @param code 验证码
     * @param uuid 唯一标识
     * @return 结果
     */
    public void validateCaptcha(String username, String code, String uuid)
    {
        boolean captchaEnabled = configService.selectCaptchaEnabled();
        if (captchaEnabled)
        {
            String verifyKey = CacheConstants.CAPTCHA_CODE_KEY + StringUtils.nvl(uuid, "");
            String captcha = redisCache.getCacheObject(verifyKey);
            if (captcha == null)
            {
                recordLoginFailure(username, MessageUtils.message("user.jcaptcha.expire"));
                throw new CaptchaExpireException();
            }
            redisCache.deleteObject(verifyKey);
            if (!captcha.equalsIgnoreCase(code))
            {
                recordLoginFailure(username, MessageUtils.message("user.jcaptcha.error"));
                throw new CaptchaException();
            }
        }
    }

    /**
     * 登录前置校验
     * @param username 用户名
     * @param password 用户密码
     */
    public void loginPreCheck(String username, String password)
    {
        // 用户名或密码为空 错误
        if (StringUtils.isEmpty(username) || StringUtils.isEmpty(password))
        {
            recordLoginFailure(username, MessageUtils.message("not.null"));
            throw new UserNotExistsException();
        }
        // 密码如果不在指定范围内 错误
        if (password.length() < UserConstants.PASSWORD_MIN_LENGTH
                || password.length() > UserConstants.PASSWORD_MAX_LENGTH)
        {
            recordLoginFailure(username, MessageUtils.message("user.password.not.match"));
            throw new UserPasswordNotMatchException();
        }
        // 用户名不在指定范围内 错误
        if (username.length() < UserConstants.USERNAME_MIN_LENGTH
                || username.length() > UserConstants.USERNAME_MAX_LENGTH)
        {
            recordLoginFailure(username, MessageUtils.message("user.password.not.match"));
            throw new UserPasswordNotMatchException();
        }
        // IP黑名单校验
        String blackStr = configService.selectConfigByKey("sys.login.blackIPList");
        if (IpUtils.isMatchedIp(blackStr, IpUtils.getIpAddr()))
        {
            recordLoginFailure(username, MessageUtils.message("login.blocked"));
            throw new BlackListException();
        }
    }

    /**
     * 记录登录信息
     *
     * @param userId 用户ID
     */
    public void recordLoginInfo(Long userId)
    {
        SysUser sysUser = new SysUser();
        sysUser.setUserId(userId);
        sysUser.setLoginIp(IpUtils.getIpAddr());
        sysUser.setLoginDate(DateUtils.getNowDate());
        userService.updateUserProfile(sysUser);
    }
}
