package com.autox.qq.components;

import com.autox.common.components.JsonComponent;
import com.autox.qq.constant.QqConstants;
import com.autox.qq.entity.QqBotAccountEntity;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.NullNode;
import lombok.extern.slf4j.Slf4j;

import java.net.http.WebSocket;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;

import static com.autox.qq.constant.QqGatewayConstants.*;
import static com.autox.qq.enums.QqOnlineStatus.*;
import static java.util.concurrent.TimeUnit.MILLISECONDS;

/** 单次连接独占监听器。断线后仅移交会话游标，旧连接不能更改新连接的在线状态。 */
@Slf4j
final class QqGatewaySession implements WebSocket.Listener {
    private final QqBotAccountEntity bot;
    private final JsonComponent json;
    private final QqGroupEvents events;
    private final ScheduledExecutorService timer;
    private final StringBuilder buffer = new StringBuilder();
    private volatile QqGateway.State state = new QqGateway.State(CONNECTING, null);
    private volatile boolean closed;
    private WebSocket socket;
    private String token;
    private String sessionId;
    private Long sequence;
    private boolean pendingAck;
    private boolean resuming;
    private ScheduledFuture<?> heartbeat;
    private ScheduledFuture<?> timeout;
    private int retryMs = SYNC_MS;
    private long retryAt;

    QqGatewaySession(QqBotAccountEntity bot, JsonComponent json, QqGroupEvents events,
                     ScheduledExecutorService timer, QqGatewaySession previous) {
        this.bot = bot;
        this.json = json;
        this.events = events;
        this.timer = timer;
        if (previous != null) {
            sessionId = previous.sessionId;
            sequence = previous.sequence;
            retryMs = Math.min(MAX_RETRY_MS, previous.retryMs * 2);
        }
    }

    boolean matches(QqBotAccountEntity current) {
        return current != null && Objects.equals(bot.getVersion(), current.getVersion())
                && Objects.equals(bot.getAppId(), current.getAppId());
    }

    QqGateway.State state() { return state; }
    boolean closed() { return closed; }
    boolean retryDue() { return closed && System.nanoTime() - retryAt >= 0; }

    synchronized void prepare(String accessToken) {
        if (closed) return;
        token = QqConstants.QQ_BOT_AUTH_PREFIX + accessToken;
        timeout = timer.schedule(this::checkReady, TIMEOUT.toMillis(), MILLISECONDS);
    }

    private synchronized void checkReady() {
        if (state.status() != ONLINE) fail("网关握手或鉴权超时");
    }

    @Override
    public synchronized void onOpen(WebSocket ws) {
        if (closed) {
            ws.abort();
            return;
        }
        socket = ws;
        ws.request(1);
    }

    @Override
    public CompletionStage<?> onText(WebSocket ws, CharSequence text, boolean last) {
        if (closed) return null;
        try {
            // 文本帧可能被拆分，必须拼完整后再解析，并限制累积内存。
            if (buffer.length() + text.length() > MAX_FRAME_CHARS) {
                fail("网关消息过大");
                return null;
            }
            buffer.append(text);
            if (last) {
                JsonNode frame = json.fromJson(buffer.toString(), JsonNode.class);
                buffer.setLength(0);
                handle(frame);
            }
            if (!closed) ws.request(1);
        } catch (RuntimeException ex) {
            fail("网关事件处理失败");
        }
        return null;
    }

    private void handle(JsonNode frame) {
        JsonNode data = frame.path("d");
        int op = frame.path("op").asInt(-1);
        if (op == DISPATCH) {
            dispatch(frame);
            return;
        }
        synchronized (this) {
            if (closed) return;
            switch (op) {
                case HELLO -> identify(data.path("heartbeat_interval").asInt());
                case ACK -> pendingAck = false;
                case RECONNECT -> fail("网关要求重新连接");
                case INVALID_SESSION -> invalidate("网关会话无效");
                default -> { /* 忽略不影响连接状态的扩展操作码。 */ }
            }
        }
    }

    private void identify(int interval) {
        if (interval < MIN_INTERVAL_MS || heartbeat != null) {
            fail("网关心跳参数异常");
            return;
        }
        // 新连接订阅群事件；重连沿用最后已成功处理的序号，避免跳过尚未入库的事件。
        if (sessionId != null && sequence != null) {
            resuming = true;
            send(Map.of("op", RESUME, "d", Map.of("token", token, "session_id", sessionId, "seq", sequence)));
        } else {
            send(Map.of("op", IDENTIFY, "d", Map.of("token", token, "intents", GROUP_INTENT,
                    "shard", List.of(0, 1), "properties", Map.of("$language", "java", "$sdk", "auto-x"))));
        }
        token = null;
        if (!closed) heartbeat = timer.scheduleWithFixedDelay(this::beat, interval, interval, MILLISECONDS);
    }

    private void dispatch(JsonNode frame) {
        String type = frame.path("t").asText();
        boolean ready = READY.equals(type);
        boolean resumed = RESUMED.equals(type);
        // 群记录写入不能持有心跳锁，否则慢查询会拖延其他机器人的心跳。
        // 恢复会话时服务器可能在恢复确认前重放离线事件，不能跳过这些事件直接推进游标。
        if (!ready && !resumed) {
            if (state.status() != ONLINE && !resuming) return;
            events.accept(bot, frame);
        }
        synchronized (this) {
            if (closed) return;
            if (frame.path("s").isIntegralNumber()) sequence = frame.get("s").longValue();
            if (!ready && !resumed) return;
            if (ready) sessionId = frame.path("d").path("session_id").asText(null);
            if (heartbeat == null || sessionId == null || sessionId.isBlank()) {
                invalidate("网关鉴权响应异常");
                return;
            }
            resuming = false;
            timeout.cancel(false);
            retryMs = SYNC_MS;
            state = new QqGateway.State(ONLINE, null);
        }
    }

    synchronized void beat() {
        if (closed) return;
        if (pendingAck) {
            fail("网关心跳确认超时");
            return;
        }
        pendingAck = true;
        send(Map.of("op", HEARTBEAT, "d", sequence == null ? NullNode.instance : sequence));
    }

    private void send(Object payload) {
        try {
            socket.sendText(json.toJson(payload), true).whenComplete((result, error) -> {
                if (error != null) fail("网关消息发送失败");
            });
        } catch (RuntimeException ex) {
            fail("网关消息发送失败");
        }
    }

    @Override
    public synchronized CompletionStage<?> onClose(WebSocket ws, int code, String reason) {
        if (closed) return null;
        String error = "网关关闭连接，状态码 " + code;
        if (code == SESSION_EXPIRED || code == SEQUENCE_INVALID) invalidate(error);
        else fail(error);
        return null;
    }

    @Override
    public void onError(WebSocket ws, Throwable error) { fail("网关网络连接异常"); }

    private void invalidate(String error) {
        sessionId = null;
        sequence = null;
        fail(error);
    }

    synchronized void fail(String error) {
        if (closed) return;
        log.warn("QQ 机器人连接中断，编号={}，原因={}，重试间隔={}毫秒", bot.getId(), error, retryMs);
        state = new QqGateway.State(OFFLINE, error);
        retryAt = System.nanoTime() + MILLISECONDS.toNanos(retryMs);
        stop();
    }

    synchronized void stop() {
        closed = true;
        token = null;
        if (heartbeat != null) heartbeat.cancel(false);
        if (timeout != null) timeout.cancel(false);
        if (socket != null) socket.abort();
    }
}
