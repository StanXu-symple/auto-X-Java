package com.autox.common.constant;

/**
 * HTTP 请求头与链路追踪常量类
 */
public final class HeaderConstants {

    private HeaderConstants() {
    }

    /**
     * 标准认证请求头
     */
    public static final String AUTHORIZATION = "Authorization";

    /**
     * Bearer 令牌前缀
     */
    public static final String BEARER_PREFIX = "Bearer ";

    /**
     * 请求链路追踪标识头
     */
    public static final String X_REQUEST_ID = "X-Request-Id";

    /**
     * SLF4J MDC 链路追踪键名
     */
    public static final String MDC_TRACE_ID_KEY = "traceId";

    /**
     * 服务间 OpenFeign 内部调用认证令牌头
     */
    public static final String X_INTERNAL_SERVICE_TOKEN = "X-Internal-Service-Token";

    /**
     * 服务间调用来源标识头
     */
    public static final String X_INTERNAL_CALLER = "X-Internal-Caller";

    /**
     * 腾讯 QQ 开放平台 Webhook Ed25519 签名头
     */
    public static final String QQ_SIGNATURE_ED25519 = "X-Signature-Ed25519";

    /**
     * 腾讯 QQ 开放平台 Webhook 时间戳头
     */
    public static final String QQ_SIGNATURE_TIMESTAMP = "X-Signature-Timestamp";
}
