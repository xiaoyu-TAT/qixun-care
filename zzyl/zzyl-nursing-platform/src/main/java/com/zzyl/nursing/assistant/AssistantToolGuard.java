package com.zzyl.nursing.assistant;

import com.zzyl.common.constant.Constants;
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

@Component
@RequiredArgsConstructor
public class AssistantToolGuard
{
    private static final Pattern SUBJECT = Pattern.compile("qx-([1-9][0-9]{0,18})-(0|[1-9][0-9]{0,2})");
    private static final Map<String, Integer> ACTIONS = Map.of(
        "reservations", 1, "basic", 2, "health", 4, "tasks", 8, "alerts", 16, "contracts", 32);
    private static final Map<Integer, String> PERMISSIONS = Map.of(
        1, "nursing:assistant:reservation", 2, "nursing:assistant:basic", 4, "nursing:assistant:health",
        8, "nursing:assistant:tasks", 16, "nursing:assistant:alerts", 32, "nursing:assistant:contracts");
    private static final Map<Integer, String> BUSINESS = Map.of(
        8, "nursing:care:list", 16, "nursing:alertData:list", 32, "nursing:checkIn:query");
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

    // 扩大到全员任务时也切换会话，降权后不能继续使用主管的历史上下文。
    static int mask(LoginUser login)
    {
        Set<String> permissions = login.getPermissions();
        if (SecurityUtils.isAdmin(login.getUserId()) || permissions.contains(Constants.ALL_PERMISSION)) return ALL;
        int result = 0;
        for (var entry : PERMISSIONS.entrySet())
        {
            int bit = entry.getKey();
            if (!permissions.contains(entry.getValue())) continue;
            if (BUSINESS.containsKey(bit) && !permissions.contains(BUSINESS.get(bit))) continue;
            if (bit == 8)
            {
                if (permissions.contains("nursing:care:manage")) result |= MANAGE;
                else if (!permissions.contains("nursing:care:execute")) continue;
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
            throw new ServiceException("工作流授权未通过，请联系管理员检查回调配置。", 403);
        }
        Matcher match = SUBJECT.matcher(subject == null ? "" : subject);
        if (!match.matches()) throw denied();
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
        if (bit == null || (!SecurityUtils.isAdmin(login.getUserId())
            && !login.getPermissions().contains(Constants.ALL_PERMISSION)
            && !login.getPermissions().contains("nursing:assistant:chat"))) throw denied();
        return authorize(login.getUserId(), mask(login), bit);
    }

    private Viewer authorize(long userId, int mask, int bit)
    {
        boolean manager = bit == 8 && (mask & MANAGE) != 0;
        if (mask > ALL || !PERMISSIONS.containsKey(bit) || (mask & bit) == 0
            || !access.allowed(userId, PERMISSIONS.get(bit))
            || (BUSINESS.containsKey(bit) && !access.allowed(userId, BUSINESS.get(bit)))
            || (bit == 8 && !access.allowed(userId, manager ? "nursing:care:manage" : "nursing:care:execute")))
        {
            throw denied();
        }
        return new Viewer(userId, manager);
    }

    private ServiceException denied()
    {
        return new ServiceException("你没有查询该信息的权限，请联系管理员授权。", 403);
    }
}
