package com.zzyl.nursing.iot;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zzyl.common.constant.CacheConstants;
import com.zzyl.common.core.domain.model.LoginUser;
import com.zzyl.common.core.redis.RedisCache;
import com.zzyl.common.utils.SecurityUtils;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

/**
 * 管理报警实时连接，按收件范围和看板权限推送变更通知。
 *
 * @author zzyl
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class AlertSocket extends TextWebSocketHandler implements HandshakeInterceptor, SubProtocolCapable
{
    private static final String PROTOCOL = "zzyl.alerts";
    private static final String ACCESS = "alertAccess";
    /** 握手时依次提交报警子协议和一次性票据。 */
    private static final int HANDSHAKE_PROTOCOL_COUNT = 2;
    private static final String HEARTBEAT_REQUEST = "ping";
    private static final String HEARTBEAT_RESPONSE = "pong";

    private final RedisCache sessions;
    private final ObjectMapper json;
    private final Map<String, Access> tickets = new ConcurrentHashMap<>();
    private final Map<String, WebSocketSession> clients = new ConcurrentHashMap<>();

    @RequiredArgsConstructor
    private static class Access
    {
        private final Long userId;
        private final String loginKey;
        private final long expires;
    }

    /** 仅在本机内存中保留一次性连接票据。URL 和消息中都不携带管理端令牌。 */
    public String issue(LoginUser login)
    {
        long now = System.currentTimeMillis();
        tickets.values().removeIf(item -> item.expires <= now);
        String ticket = "ticket." + UUID.randomUUID();
        tickets.put(ticket, new Access(login.getUserId(), CacheConstants.LOGIN_TOKEN_KEY + login.getToken(), now + 30000));
        return ticket;
    }

    @Override
    public List<String> getSubProtocols()
    {
        return List.of(PROTOCOL);
    }

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler handler, Map<String, Object> attributes)
    {
        List<String> protocols = request.getHeaders().getValuesAsList("Sec-WebSocket-Protocol");
        if (protocols.size() == HANDSHAKE_PROTOCOL_COUNT && PROTOCOL.equals(protocols.get(0)))
        {
            Access access = tickets.remove(protocols.get(1));
            if (access != null && access.expires > System.currentTimeMillis() && current(access) != null)
            {
                attributes.put(ACCESS, access);
                return true;
            }
        }
        response.setStatusCode(HttpStatus.FORBIDDEN);
        return false;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                               WebSocketHandler handler, Exception error)
    {
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session)
    {
        clients.put(session.getId(), new ConcurrentWebSocketSessionDecorator(session, 5000, 65536));
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status)
    {
        clients.remove(session.getId());
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws IOException
    {
        WebSocketSession client = clients.get(session.getId());
        if (client == null || !HEARTBEAT_REQUEST.equals(message.getPayload())
            || current((Access) session.getAttributes().get(ACCESS)) == null)
        {
            session.close(CloseStatus.POLICY_VIOLATION);
            return;
        }
        client.sendMessage(new TextMessage(HEARTBEAT_RESPONSE));
    }

    private LoginUser current(Access access)
    {
        LoginUser user = sessions.getCacheObject(access.loginKey);
        return user != null && access.userId.equals(user.getUserId()) ? user : null;
    }

    @TransactionalEventListener
    public void notifyUsers(AlertChange change)
    {
        // 值班变化只通知原收件人，床位看板无须重复刷新。
        sendChange(change, change.getNotifyType() <= AlertChange.CLAIMED);
    }

    public void retry(AlertNotice notice)
    {
        AlertRecord record = new AlertRecord();
        record.setId(notice.getAlertId());
        record.setType(notice.getType());
        sendChange(new AlertChange(record, List.of(notice.getUserId()), notice.getNotifyType()), false);
    }

    private void sendChange(AlertChange change, boolean refreshBeds)
    {
        for (WebSocketSession client : clients.values())
        {
            try
            {
                LoginUser user = current((Access) client.getAttributes().get(ACCESS));
                if (user == null)
                {
                    client.close(CloseStatus.POLICY_VIOLATION);
                    continue;
                }
                AlertRecord event = change.getRecord();
                int type = change.getNotifyType();
                if (refreshBeds && SecurityUtils.hasPermi(user.getPermissions(), "elder:floor:smart"))
                {
                    // 看板只需要刷新信号，床位和设备信息由有权限的接口返回。
                    send(client, Map.of("notifyType", type, "isAllConsumer", true));
                }
                if (change.getRecipients().contains(user.getUserId())
                        && SecurityUtils.hasPermi(user.getPermissions(), "nursing:alertData:list"))
                {
                    send(client, Map.of("notifyType", type, "isAllConsumer", false,
                        "alertId", event.getId(), "type", event.getType()));
                }
            }
            catch (IOException | RuntimeException e)
            {
                clients.remove(client.getId());
                log.warn("S 报警推送中断，异常类型={}", e.getClass().getSimpleName());
            }
        }
    }

    private void send(WebSocketSession client, Map<String, Object> message) throws IOException
    {
        client.sendMessage(new TextMessage(json.writeValueAsString(message)));
    }
}
