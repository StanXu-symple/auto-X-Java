package com.autox.ai.components;

import com.autox.common.components.JsonComponent;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 智能体对话 SSE 实时增量事件分发中心组件
 *
 * 核心流式机制：
 * 1. 按 turnId 维护短期事件环形缓冲与当前在线的 SseEmitter 订阅者集合；
 * 2. 新连接接入时先回放该轮次已产生的历史缓冲帧（支持前端断线重连或晚于任务启动接入），若已进入终态则立即发送终态帧并关闭；
 * 3. 输出帧严格遵循前端 agentChat.ts 协议（纯 data: JSON 帧，包含 status、reasoning、output、done、error 事件类型）。
 */
@Component
public class AgentChatSseHubComponent {

    private static final long SSE_TIMEOUT_MILLIS = 3_600_000L;
    private static final int MAX_BUFFERED_EVENTS_PER_TURN = 500;

    private final JsonComponent jsonComponent;
    private final Map<String, CopyOnWriteArrayList<SseEmitter>> subscribers = new ConcurrentHashMap<>();
    private final Map<String, List<String>> historyBuffers = new ConcurrentHashMap<>();

    public AgentChatSseHubComponent(JsonComponent jsonComponent) {
        this.jsonComponent = jsonComponent;
    }

    /**
     * 为指定消息轮次注册 SSE 订阅器，并按需回放已有缓冲帧或终态帧
     */
    public SseEmitter subscribe(String turnId, String currentTurnStatus, String currentTurnError) {
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MILLIS);
        CopyOnWriteArrayList<SseEmitter> list = subscribers.computeIfAbsent(turnId, k -> new CopyOnWriteArrayList<>());
        list.add(emitter);

        Runnable cleanup = () -> list.remove(emitter);
        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(e -> cleanup.run());

        List<String> snapshot;
        synchronized (historyBuffers) {
            List<String> buf = historyBuffers.get(turnId);
            snapshot = buf != null ? new ArrayList<>(buf) : List.of();
        }
        for (String jsonFrame : snapshot) {
            sendRawJsonFrame(emitter, jsonFrame, list);
        }

        if ("succeeded".equals(currentTurnStatus) || "cancelled".equals(currentTurnStatus)) {
            String doneJson = jsonComponent.toJson(Map.of(
                    "type", "done",
                    "status", currentTurnStatus,
                    "turn_id", turnId
            ));
            sendRawJsonFrame(emitter, doneJson, list);
            emitter.complete();
        } else if ("failed".equals(currentTurnStatus)) {
            String errJson = jsonComponent.toJson(Map.of(
                    "type", "error",
                    "phase", "failed",
                    "message", currentTurnError != null ? currentTurnError : "生成失败",
                    "turn_id", turnId
            ));
            sendRawJsonFrame(emitter, errJson, list);
            emitter.complete();
        } else if (snapshot.isEmpty()) {
            String statusJson = jsonComponent.toJson(Map.of(
                    "type", "status",
                    "phase", currentTurnStatus,
                    "label", "queued".equals(currentTurnStatus) ? "排队等待生成" : "正在思考与创作",
                    "status", currentTurnStatus,
                    "turn_id", turnId
            ));
            sendRawJsonFrame(emitter, statusJson, list);
        }
        return emitter;
    }

    public void publishStatus(String turnId, String phase, String label, String status) {
        Map<String, Object> evt = new LinkedHashMap<>();
        evt.put("type", "status");
        evt.put("phase", phase);
        evt.put("label", label);
        evt.put("status", status);
        evt.put("turn_id", turnId);
        broadcast(turnId, evt, false);
    }

    public void publishDelta(String turnId, String deltaType, String deltaText) {
        if (deltaText == null || deltaText.isEmpty()) {
            return;
        }
        Map<String, Object> evt = new LinkedHashMap<>();
        evt.put("type", deltaType);
        evt.put("delta", deltaText);
        evt.put("turn_id", turnId);
        broadcast(turnId, evt, false);
    }

    public void publishDone(String turnId, String terminalStatus) {
        Map<String, Object> evt = new LinkedHashMap<>();
        evt.put("type", "done");
        evt.put("status", terminalStatus);
        evt.put("turn_id", turnId);
        broadcast(turnId, evt, true);
    }

    public void publishError(String turnId, String errorMessage) {
        Map<String, Object> evt = new LinkedHashMap<>();
        evt.put("type", "error");
        evt.put("phase", "failed");
        evt.put("message", errorMessage != null ? errorMessage : "生成异常");
        evt.put("turn_id", turnId);
        broadcast(turnId, evt, true);
    }

    public void clearConversationTurns(List<String> turnIds) {
        if (turnIds == null) {
            return;
        }
        for (String tid : turnIds) {
            synchronized (historyBuffers) {
                historyBuffers.remove(tid);
            }
            CopyOnWriteArrayList<SseEmitter> list = subscribers.remove(tid);
            if (list != null) {
                String deletedJson = jsonComponent.toJson(Map.of("type", "deleted", "turn_id", tid));
                for (SseEmitter emitter : list) {
                    try {
                        emitter.send(SseEmitter.event().data(deletedJson));
                        emitter.complete();
                    } catch (Exception ignored) {
                    }
                }
            }
        }
    }

    private void broadcast(String turnId, Map<String, Object> eventPayload, boolean terminal) {
        String jsonFrame = jsonComponent.toJson(eventPayload);
        synchronized (historyBuffers) {
            List<String> buf = historyBuffers.computeIfAbsent(turnId, k -> new ArrayList<>());
            if (buf.size() < MAX_BUFFERED_EVENTS_PER_TURN) {
                buf.add(jsonFrame);
            }
        }
        CopyOnWriteArrayList<SseEmitter> list = subscribers.get(turnId);
        if (list == null) {
            return;
        }
        for (SseEmitter emitter : list) {
            sendRawJsonFrame(emitter, jsonFrame, list);
            if (terminal) {
                try {
                    emitter.complete();
                } catch (Exception ignored) {
                }
            }
        }
        if (terminal) {
            subscribers.remove(turnId);
        }
    }

    private void sendRawJsonFrame(SseEmitter emitter, String jsonFrame, CopyOnWriteArrayList<SseEmitter> ownerList) {
        try {
            emitter.send(SseEmitter.event().data(jsonFrame));
        } catch (Exception ex) {
            ownerList.remove(emitter);
        }
    }
}
