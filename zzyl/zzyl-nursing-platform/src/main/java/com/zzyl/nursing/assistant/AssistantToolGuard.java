package com.zzyl.nursing.assistant;

import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.assistant.mapper.AssistantAccessMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
@RequiredArgsConstructor
public class AssistantToolGuard
{
    private static final Pattern SUBJECT = Pattern.compile("qx-([1-9][0-9]{0,18})-([0-7])");
    private static final Map<Integer, String> ACTIONS = Map.of(
        1, "nursing:assistant:reservation", 2, "nursing:assistant:basic", 4, "nursing:assistant:health");

    private final DifyProperties properties;
    private final AssistantAccessMapper access;

    /** 只接受工作流环境密钥和由栖巡后端指定的 Dify 系统用户，身份不来自模型参数。 */
    public void check(String token, String subject, int bit)
    {
        String expected = properties.getWorkflowToken();
        if (!StringUtils.hasText(expected) || !StringUtils.hasText(token)
            || !MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), token.getBytes(StandardCharsets.UTF_8)))
        {
            throw new ServiceException("工作流授权未通过，请联系管理员检查回调配置。", 403);
        }
        Matcher match = SUBJECT.matcher(subject == null ? "" : subject);
        if (!match.matches() || !ACTIONS.containsKey(bit) || (Integer.parseInt(match.group(2)) & bit) == 0)
        {
            throw denied();
        }
        long userId;
        try
        {
            userId = Long.parseLong(match.group(1));
        }
        catch (NumberFormatException ex)
        {
            throw denied();
        }
        if (!access.allowed(userId, ACTIONS.get(bit)))
        {
            throw denied();
        }
    }

    private ServiceException denied()
    {
        return new ServiceException("你没有查询该信息的权限，请联系管理员授权。", 403);
    }
}
