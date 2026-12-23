package com.zzyl.nursing.iot;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zzyl.common.constant.CacheConstants;
import com.zzyl.common.core.domain.model.LoginUser;
import com.zzyl.common.core.redis.RedisCache;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.socket.WebSocketSession;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AlertSocketTest
{
    private final RedisCache sessions = mock(RedisCache.class);
    private final AlertSocket socket = new AlertSocket(sessions, new ObjectMapper());

    @Test
    void refusesMissingAndReusedTickets() throws Exception
    {
        ServerHttpRequest request = mock(ServerHttpRequest.class);
        ServerHttpResponse response = mock(ServerHttpResponse.class);
        HttpHeaders headers = new HttpHeaders();
        when(request.getHeaders()).thenReturn(headers);
        assertFalse(socket.beforeHandshake(request, response, socket, new HashMap<>()));
        String ticket = socket.issue(login(7L));
        headers.set("Sec-WebSocket-Protocol", "zzyl.alerts, " + ticket);
        assertTrue(socket.beforeHandshake(request, response, socket, new HashMap<>()));
        assertFalse(socket.beforeHandshake(request, response, socket, new HashMap<>()));
    }

    @Test
    void sendsOnlyToLoggedInRecipientsAndRechecksSessionBeforeDelivery() throws Exception
    {
        WebSocketSession nurse = connect(7L);
        WebSocketSession other = connect(8L);
        AlertRecord record = new AlertRecord();
        record.setId(15L);
        record.setType(0);
        record.setDataValue("sensitive-reading");
        AlertChange change = new AlertChange(record, List.of(7L), false);
        socket.notifyUsers(change);
        verify(nurse).sendMessage(argThat(m -> m.getPayload().toString().contains("\"alertId\":15")
                && !m.getPayload().toString().contains("sensitive-reading")));
        verify(other, never()).sendMessage(any());
        when(sessions.getCacheObject(CacheConstants.LOGIN_TOKEN_KEY + "demo-7")).thenReturn(null);
        socket.notifyUsers(change);
        verify(nurse, times(1)).sendMessage(any());
        verify(nurse).close(any());
    }

    private WebSocketSession connect(Long id) throws Exception
    {
        String ticket = socket.issue(login(id));
        ServerHttpRequest request = mock(ServerHttpRequest.class);
        HttpHeaders headers = new HttpHeaders();
        headers.set("Sec-WebSocket-Protocol", "zzyl.alerts, " + ticket);
        when(request.getHeaders()).thenReturn(headers);
        Map<String, Object> attributes = new HashMap<>();
        assertTrue(socket.beforeHandshake(request, mock(ServerHttpResponse.class), socket, attributes));
        WebSocketSession session = mock(WebSocketSession.class);
        when(session.getId()).thenReturn("connection-" + id);
        when(session.getAttributes()).thenReturn(attributes);
        when(session.isOpen()).thenReturn(true);
        socket.afterConnectionEstablished(session);
        return session;
    }

    private LoginUser login(Long id)
    {
        LoginUser login = new LoginUser();
        login.setUserId(id);
        login.setToken("demo-" + id);
        login.setPermissions(Set.of("nursing:alertData:list"));
        when(sessions.getCacheObject(CacheConstants.LOGIN_TOKEN_KEY + login.getToken())).thenReturn(login);
        return login;
    }
}
