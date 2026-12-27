package com.zzyl.nursing.assistant;

import com.zzyl.common.constant.Constants;
import com.zzyl.common.constant.HttpStatus;
import com.zzyl.common.core.domain.model.LoginUser;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.common.utils.SecurityUtils;
import com.zzyl.nursing.assistant.mapper.AssistantAccessMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 校验工作流回调与员工直接查询的身份，并按当前权限确定可见范围。
 *
 * @author zzyl
 */
@Component
@RequiredArgsConstructor
public class AssistantToolGuard
{
    private static final Pattern SUBJECT = Pattern.compile("qx-([1-9][0-9]{0,18})-(0|[1-9][0-9]{0,2})");
    private static final int TASKS = 8;
    private static final String MANAGE_TASKS = "nursing:care:manage";
    private static final String EXECUTE_TASKS = "nursing:care:execute";
    private static final Map<String, Integer> ACTIONS = Map.of(
        "reservations", 1, "basic", 2, "health", 4, "tasks", TASKS, "alerts", 16, "contracts", 32);
    private static final Map<Integer, String> PERMISSIONS = Map.of(
        1, "nursing:assistant:reservation", 2, "nursing:assistant:basic", 4, "nursing:assistant:health",
        TASKS, "nursing:assistant:tasks", 16, "nursing:assistant:alerts", 32, "nursing:assistant:contracts");
    private static final Map<Integer, String> BUSINESS = Map.of(
        TASKS, "nursing:care:list", 16, "nursing:alertData:list", 32, "nursing:checkIn:query");
    private static final int MANAGE = 64;
    private static final int ALL = 127;
    private final DifyProperties properties;
    private final AssistantAccessMapper access;

    @Getter
    @RequiredArgsConstructor
    public static class Viewer
    {
        private final long userId;
        private final boolean manager;
    }

    /** 扩大到全员任务时也切换会话，降权后不能继续使用主管的历史上下文。 */
    static int mask(LoginUser login)
    {
        Set<String> permissions = login.getPermissions();
        if (SecurityUtils.isAdmin(login.getUserId()) || permissions.contains(Constants.ALL_PERMISSION))
        {
            return ALL;
        }
        int result = 0;
        for (var entry : PERMISSIONS.entrySet())
        {
            int bit = entry.getKey();
            if (!permissions.contains(entry.getValue()))
            {
                continue;
            }
            if (BUSINESS.containsKey(bit) && !permissions.contains(BUSINESS.get(bit)))
            {
                continue;
            }
            if (bit == TASKS)
            {
                if (permissions.contains(MANAGE_TASKS))
                {
                    result |= MANAGE;
                }
                else if (!permissions.contains(EXECUTE_TASKS))
                {
                    continue;
                }
            }
            result |= bit;
        }
        return result;
    }

    /** 只接受工作流环境密钥和由栖巡后端指定的 Dify 系统用户，身份不来自模型参数。 */
    public Viewer check(String token, String subject, int bit)
    {
        String expected = properties.getWorkflowToken();
        if (!StringUtils.hasText(expected) || !StringUtils.hasText(token)
            || !MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), token.getBytes(StandardCharsets.UTF_8)))
        {
            throw new ServiceException("工作流授权未通过，请联系管理员检查回调配置。", HttpStatus.FORBIDDEN);
        }
        Matcher match = SUBJECT.matcher(subject == null ? "" : subject);
        if (!match.matches())
        {
            throw denied();
        }
        try
        {
            return authorize(Long.parseLong(match.group(1)), Integer.parseInt(match.group(2)), bit);
        }
        catch (NumberFormatException ex)
        {
            throw denied();
        }
    }

    public Viewer signedIn(LoginUser login, String action)
    {
        Integer bit = ACTIONS.get(action);
        if (bit == null || !canChat(login))
        {
            throw denied();
        }
        return authorize(login.getUserId(), mask(login), bit);
    }

    private static boolean canChat(LoginUser login)
    {
        return SecurityUtils.isAdmin(login.getUserId())
            || login.getPermissions().contains(Constants.ALL_PERMISSION)
            || login.getPermissions().contains("nursing:assistant:chat");
    }

    private Viewer authorize(long userId, int mask, int bit)
    {
        // 先核对会话中的工具范围，再逐项检查当前授权，防止沿用已撤销的权限。
        if (mask > ALL || !PERMISSIONS.containsKey(bit) || (mask & bit) == 0)
        {
            throw denied();
        }
        if (!access.allowed(userId, PERMISSIONS.get(bit)))
        {
            throw denied();
        }
        String businessPermission = BUSINESS.get(bit);
        if (businessPermission != null && !access.allowed(userId, businessPermission))
        {
            throw denied();
        }
        boolean manager = bit == TASKS && (mask & MANAGE) != 0;
        if (bit == TASKS && !access.allowed(userId, manager ? MANAGE_TASKS : EXECUTE_TASKS))
        {
            throw denied();
        }
        return new Viewer(userId, manager);
    }

    private ServiceException denied()
    {
        return new ServiceException("你没有查询该信息的权限，请联系管理员授权。", HttpStatus.FORBIDDEN);
    }
}
