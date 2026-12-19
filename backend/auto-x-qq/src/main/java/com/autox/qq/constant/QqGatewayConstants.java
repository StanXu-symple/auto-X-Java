package com.autox.qq.constant;

import java.time.Duration;

/** 腾讯网关协议及连接保护参数。 */
public final class QqGatewayConstants {
    private QqGatewayConstants() {}

    public static final String URL = "https://api.sgroup.qq.com/gateway/bot";
    public static final String APP_HEADER = "X-Union-Appid";
    public static final int GROUP_INTENT = 1 << 25;
    public static final int DISPATCH = 0, HEARTBEAT = 1, IDENTIFY = 2, RESUME = 6,
            RECONNECT = 7, INVALID_SESSION = 9, HELLO = 10, ACK = 11;
    public static final String READY = "READY", RESUMED = "RESUMED";
    public static final int SESSION_EXPIRED = 4009, SEQUENCE_INVALID = 4007;
    public static final int MAX_FRAME_CHARS = 1024 * 1024;
    public static final int MIN_INTERVAL_MS = 1000;
    public static final int SYNC_MS = 5000, MAX_RETRY_MS = 300000;
    public static final int CONNECT_THREADS = 4;
    public static final Duration TIMEOUT = Duration.ofSeconds(20);
}
