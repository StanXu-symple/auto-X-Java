package com.autox.qq.components;

import com.autox.common.components.CredentialCipherComponent;
import com.autox.common.components.JsonComponent;
import com.autox.qq.config.QqGatewayProperties;
import com.autox.qq.entity.QqBotAccountEntity;
import com.autox.qq.mapper.QqBotAccountMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.stream.Collectors;

import static com.autox.qq.constant.QqGatewayConstants.*;
import static com.autox.qq.enums.QqOnlineStatus.*;

/** 主服务进程内按机器人维护独立连接，网络调用不阻塞业务定时任务。 */
@Component
@RequiredArgsConstructor
public class TencentQqGateway implements QqGateway {
    private final QqGatewayProperties properties;
    private final QqBotAccountMapper bots;
    private final CredentialCipherComponent cipher;
    private final QqOpenApiClient api;
    private final JsonComponent json;
    private final QqGroupEvents events;
    private final Map<Integer, QqGatewaySession> sessions = new ConcurrentHashMap<>();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
    private final ExecutorService connectors = Executors.newFixedThreadPool(CONNECT_THREADS);
    private final ScheduledThreadPoolExecutor timer = new ScheduledThreadPoolExecutor(1);
    private boolean stopped;

    @Override
    public State state(QqBotAccountEntity bot) {
        if (!Boolean.TRUE.equals(bot.getIsEnabled())) return new State(DISABLED, null);
        if (!enabled()) return new State(OFFLINE, "QQ 网关调度已关闭");
        QqGatewaySession session = sessions.get(bot.getId());
        return session != null && session.matches(bot) ? session.state() : new State(CONNECTING, null);
    }

    private boolean enabled() {
        return properties.isSchedulerEnabled() && properties.isGatewayEnabled();
    }

    /** 只读取已提交的启用账号。换密、停用及删除均先关闭旧连接，避免旧回调污染新状态。 */
    @Scheduled(fixedDelay = SYNC_MS, initialDelay = SYNC_MS)
    public synchronized void sync() {
        if (stopped) return;
        if (!enabled()) {
            sessions.values().forEach(QqGatewaySession::stop);
            sessions.clear();
            return;
        }
        Map<Integer, QqBotAccountEntity> active = bots.selectList(Wrappers.<QqBotAccountEntity>lambdaQuery()
                .eq(QqBotAccountEntity::getIsEnabled, true)).stream()
                .collect(Collectors.toMap(QqBotAccountEntity::getId, bot -> bot));
        sessions.entrySet().removeIf(entry -> {
            if (entry.getValue().matches(active.get(entry.getKey()))) return false;
            entry.getValue().stop();
            return true;
        });
        for (QqBotAccountEntity bot : active.values()) {
            QqGatewaySession previous = sessions.get(bot.getId());
            if (previous != null && !previous.retryDue()) continue;
            QqGatewaySession next = new QqGatewaySession(bot, json, events, timer, previous);
            sessions.put(bot.getId(), next);
            connectors.execute(() -> connect(bot, next));
        }
    }

    private void connect(QqBotAccountEntity bot, QqGatewaySession session) {
        if (session.closed()) return;
        String stage = "获取机器人令牌失败";
        try {
            String token = api.fetchAccessToken(bot.getAppId(), cipher.decrypt(bot.getEncryptedAppSecret()));
            stage = "无法查询 QQ 网关";
            URI url = api.gatewayUrl(bot.getAppId(), token);
            if (session.closed()) return;
            stage = "无法建立 WebSocket 连接";
            session.prepare(token);
            http.newWebSocketBuilder().connectTimeout(TIMEOUT).buildAsync(url, session)
                    .exceptionally(error -> {
                        session.fail("WebSocket 握手失败");
                        return null;
                    });
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            session.fail("连接任务中断");
        } catch (Exception ex) {
            // 不输出上游正文或异常文本，防止请求中的凭据进入日志或管理接口。
            session.fail(stage);
        }
    }

    /** 服务关闭时中止所有连接和重试。 */
    @PreDestroy
    public synchronized void shutdown() {
        stopped = true;
        sessions.values().forEach(QqGatewaySession::stop);
        sessions.clear();
        connectors.shutdownNow();
        timer.shutdownNow();
    }
}
