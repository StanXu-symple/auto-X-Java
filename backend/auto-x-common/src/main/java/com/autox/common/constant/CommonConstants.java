package com.autox.common.constant;

/**
 * 通用业务与分页常量类
 */
public final class CommonConstants {

    private CommonConstants() {
    }

    /**
     * 默认页码（1 起始）
     */
    public static final int DEFAULT_PAGE = 1;

    /**
     * 默认每页条数
     */
    public static final int DEFAULT_PAGE_SIZE = 15;

    /**
     * 单页最大允许条数
     */
    public static final int MAX_PAGE_SIZE = 200;

    /**
     * 后台执行器在线状态标识（用于兼容前端状态胶囊展示）
     */
    public static final String WORKER_STATUS_ONLINE = "online";

    /**
     * 单例配置表固定主键 ID
     */
    public static final int SINGLETON_CONFIG_ID = 1;

    /**
     * X 官方 API Bearer 凭据固定主键 ID
     */
    public static final int X_OFFICIAL_CREDENTIAL_ID = 1;

    /**
     * twscrape Cookie 凭据固定主键 ID
     */
    public static final int X_TWSCRAPE_CREDENTIAL_ID = 2;

    /**
     * 密文版本前缀
     */
    public static final String CIPHER_VERSION_PREFIX = "v1.";

    /**
     * 凭据掩码前缀
     */
    public static final String MASK_PREFIX = "••••••••";

    /**
     * 默认缓存有效期（秒）
     */
    public static final int DEFAULT_CREDENTIAL_CACHE_TTL_SECONDS = 300;
}
