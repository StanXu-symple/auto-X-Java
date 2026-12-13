package com.autox.common.constant;

/**
 * Nacos 注册中心与服务发现常量类
 */
public final class NacosConstants {

    private NacosConstants() {
    }

    /**
     * 默认服务分组名称
     */
    public static final String DEFAULT_GROUP = "X_SENTINEL";

    /**
     * 默认共享配置 Data ID
     */
    public static final String DEFAULT_CONFIG_DATA_ID = "x-sentinel-config.json";

    /**
     * 主后端聚合服务注册名
     */
    public static final String BACKEND_SERVICE_NAME = "xsentinel-backend";

    /**
     * 小红书独立执行器服务注册名
     */
    public static final String XHS_WORKER_SERVICE_NAME = "xsentinel-xhs-worker";
}
