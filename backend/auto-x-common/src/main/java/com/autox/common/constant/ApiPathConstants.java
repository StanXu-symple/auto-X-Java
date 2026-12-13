package com.autox.common.constant;

/**
 * 全局 API 路径常量类
 * 统一管理对外 REST 接口、平台 Webhook 回调及微服务内部通信路径前缀
 */
public final class ApiPathConstants {

    private ApiPathConstants() {
    }

    /**
     * 管理台业务 API 统一前缀
     */
    public static final String API_V1_PREFIX = "/api/v1";

    /**
     * 服务间内部回调 API 前缀
     */
    public static final String INTERNAL_API_V1_PREFIX = "/api/v1/internal";

    /**
     * 小红书独立执行器内部任务 API 前缀
     */
    public static final String WORKER_V1_PREFIX = "/v1";

    /**
     * 腾讯 QQ 开放平台事件回调路径
     */
    public static final String QQ_WEBHOOK_PATH = "/qq/webhook";

    /**
     * 登录认证路径（免会话拦截）
     */
    public static final String AUTH_LOGIN_PATH = "/api/v1/auth/login";

    /**
     * 存活健康检查路径（免会话拦截）
     */
    public static final String HEALTH_LIVE_PATH = "/api/v1/health/live";

    /**
     * 就绪健康检查路径（免会话拦截）
     */
    public static final String HEALTH_READY_PATH = "/api/v1/health/ready";
}
