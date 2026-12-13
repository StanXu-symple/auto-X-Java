package com.autox.common.constant;

/**
 * 全局键值设置表（app_settings）的键名常量类
 */
public final class SettingKeyConstants {

    private SettingKeyConstants() {
    }

    /**
     * 轮询全局参数键：包含 global_poll_interval_seconds 与 max_concurrency
     */
    public static final String KEY_POLLING = "polling";

    /**
     * X 当前激活数据源键：包含 provider (official_api / twscrape)
     */
    public static final String KEY_X_SOURCE = "x_source";

    /**
     * QQ 默认占位符一次性初始化标记键
     */
    public static final String KEY_QQ_PLACEHOLDER_SEEDED = "qq_placeholder_defaults_seeded";

    /**
     * JSON 字段名：全局默认轮询周期（秒）
     */
    public static final String FIELD_GLOBAL_POLL_INTERVAL = "global_poll_interval_seconds";

    /**
     * JSON 字段名：最大轮询并发数
     */
    public static final String FIELD_MAX_CONCURRENCY = "max_concurrency";

    /**
     * JSON 字段名：数据源提供方
     */
    public static final String FIELD_PROVIDER = "provider";

    /**
     * JSON 字段名：初始化完成标记
     */
    public static final String FIELD_INITIALIZED = "initialized";

    /**
     * 默认全局轮询周期（秒）
     */
    public static final int DEFAULT_POLL_INTERVAL_SECONDS = 300;

    /**
     * 默认轮询并发数
     */
    public static final int DEFAULT_MAX_CONCURRENCY = 5;
}
