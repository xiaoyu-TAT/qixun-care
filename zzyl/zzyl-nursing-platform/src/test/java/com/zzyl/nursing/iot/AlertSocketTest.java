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
import org.springframework.web.socket.TextMessage;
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
    void claimOnlyRefreshesRecipientsWithoutSharingTheClaimantOrReading() throws Exception
    {
        WebSocketSession receiver = connect(7L);
        WebSocketSession other = connect(8L);
        AlertRecord record = new AlertRecord();
        record.setId(42L);
        record.setType(1);
        record.setDataValue("测试读数");
        record.setProcessorName("测试员工");
        socket.notifyUsers(new AlertChange(record, List.of(7L), AlertChange.CLAIMED));
        var message = org.mockito.ArgumentCaptor.forClass(TextMessage.class);
        verify(receiver).sendMessage(message.capture());
        assertEquals(Map.of("alertId", 42, "type", 1, "notifyType", 3, "isAllConsumer", false),
            new ObjectMapper().readValue(message.getValue().getPayload(), Map.class));
        verify(other, never()).sendMessage(any());
    }

    @Test
    void boardReceivesOnlyARefreshSignal() throws Exception
    {
        WebSocketSession board = connect(8L);
        login(8L).setPermissions(Set.of("elder:floor:smart"));
        AlertRecord record = new AlertRecord();
        record.setDeviceDescription("模拟楼栋与床位");
        socket.notifyUsers(new AlertChange(record, List.of(), AlertChange.CREATED));
        var message = org.mockito.ArgumentCaptor.forClass(TextMessage.class);
        verify(board).sendMessage(message.capture());
        assertEquals(Map.of("notifyType", 1, "isAllConsumer", true),
            new ObjectMapper().readValue(message.getValue().getPayload(), Map.class));
    }

    @Test
    void retriesWakeOnlyTheRecipientAndNeverExposeDeviceOrStaffDetails() throws Exception
    {
        WebSocketSession receiver = connect(7L);
        WebSocketSession other = connect(8L);
        var notice = new AlertNotice();
        notice.setId(5L);
        notice.setAlertId(42L);
        notice.setType(1);
        notice.setNotifyType(4);
        notice.setUserId(7L);
        socket.retry(notice);
        var message = org.mockito.ArgumentCaptor.forClass(TextMessage.class);
        verify(receiver).sendMessage(message.capture());
        assertEquals(Map.of("alertId", 42, "type", 1, "notifyType", 4, "isAllConsumer", false),
            new ObjectMapper().readValue(message.getValue().getPayload(), Map.class));
        verify(other, never()).sendMessage(any());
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
        AlertChange change = new AlertChange(record, List.of(7L), AlertChange.CREATED);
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
