package com.autox.qq.components;

import com.autox.common.components.JsonComponent;
import com.autox.qq.config.QqGatewayProperties;
import com.autox.qq.entity.QqBotAccountEntity;
import com.autox.qq.entity.QqJoinedGroupEntity;
import com.autox.qq.mapper.QqJoinedGroupMapper;
import com.autox.qq.vo.QqResponsesVO;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.net.http.WebSocket;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;

import static com.autox.qq.enums.QqOnlineStatus.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 在本地模拟网关事件，不使用外部账号或数据库。 */
class QqGatewaySessionTest {
    private final ObjectMapper mapper = new ObjectMapper().setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
    private final JsonComponent json = new JsonComponent(mapper);
    private final QqJoinedGroupMapper groups = mock(QqJoinedGroupMapper.class);
    private final QqBotAccountEntity bot = new QqBotAccountEntity();
    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor();
    private final WebSocket ws = mock(WebSocket.class);
    private QqGatewaySession session;

    private void connect() {
        bot.setId(1);
        bot.setAppId("123");
        bot.setVersion(1);
        bot.setIsEnabled(true);
        when(ws.sendText(anyString(), eq(true))).thenReturn(CompletableFuture.completedFuture(ws));
        session = new QqGatewaySession(bot, json, new QqGroupEvents(groups), timer, session);
        session.prepare("test");
        session.onOpen(ws);
        session.onText(ws, "{\"op\":10,", false);
        receive("\"d\":{\"heartbeat_interval\":45000}}");
    }

    private void receive(String raw) { session.onText(ws, raw, true); }

    private void ready() {
        receive("{\"op\":0,\"t\":\"READY\",\"s\":4,\"d\":{\"session_id\":\"abc\"}}");
    }

    @AfterEach
    void shutdown() { timer.shutdownNow(); }

    @Test
    void onlyReadyIsOnlineAndMissingAckDisconnects() throws Exception {
        connect();
        assertEquals(CONNECTING, session.state().status());
        ArgumentCaptor<String> request = ArgumentCaptor.forClass(String.class);
        verify(ws).sendText(request.capture(), eq(true));
        var identify = mapper.readTree(request.getValue());
        assertEquals(2, identify.path("op").asInt());
        assertEquals(1 << 25, identify.at("/d/intents").asInt());
        assertEquals("QQBot test", identify.at("/d/token").asText());
        ready();
        assertEquals(ONLINE, session.state().status());
        session.beat();
        receive("{\"op\":11}");
        session.beat();
        assertEquals(ONLINE, session.state().status());
        session.beat();
        assertEquals(OFFLINE, session.state().status());
        assertFalse(session.retryDue());
        verify(ws).abort();
        ready();
        assertEquals(OFFLINE, session.state().status());
    }

    @Test
    void resumeUsesLastSuccessfulSequenceAndInvalidSessionForcesIdentify() {
        connect();
        ready();
        receive("{\"op\":0,\"t\":\"GROUP_ADD_ROBOT\",\"s\":5,\"d\":{\"group_openid\":\"group\"}}");
        receive("{\"op\":7}");
        connect();
        verify(ws).sendText(argThat(text -> text.toString().contains("\"seq\":5") && text.toString().contains("\"op\":6")), eq(true));
        receive("{\"op\":0,\"t\":\"GROUP_DEL_ROBOT\",\"s\":6,\"d\":{\"group_openid\":\"group\"}}");
        receive("{\"op\":0,\"t\":\"RESUMED\"}");
        assertEquals(ONLINE, session.state().status());
        var records = ArgumentCaptor.forClass(QqJoinedGroupEntity.class);
        verify(groups, times(2)).upsertJoinedGroup(records.capture());
        assertTrue(records.getAllValues().get(0).getIsJoined());
        assertFalse(records.getValue().getIsJoined());
        receive("{\"op\":9}");
        connect();
        verify(ws, times(2)).sendText(argThat(text -> text.toString().contains("\"op\":2")), eq(true));
    }

    @Test
    void disabledAndVersionMismatchNeverReuseOnlineState() {
        connect();
        ready();
        QqBotAccountEntity changed = new QqBotAccountEntity();
        changed.setAppId(bot.getAppId());
        changed.setVersion(2);
        assertFalse(session.matches(changed));
        assertFalse(session.matches(null));
        QqGatewayProperties config = new QqGatewayProperties();
        config.setGatewayEnabled(false);
        TencentQqGateway gateway = new TencentQqGateway(config, null, null, null, json, null);
        assertEquals(OFFLINE, gateway.state(bot).status());
        bot.setIsEnabled(false);
        var status = gateway.state(bot).status();
        assertEquals(DISABLED, status);
        var body = QqResponsesVO.BotAccountVO.builder().onlineStatus(status.getCode()).build();
        assertTrue(json.toJson(body).contains("\"online_status\":\"disabled\""));
        gateway.shutdown();
    }
}
