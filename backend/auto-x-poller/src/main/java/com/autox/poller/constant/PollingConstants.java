package com.autox.poller.constant;

/**
 * X 监听轮询与数据采集常量类
 */
public final class PollingConstants {

    private PollingConstants() {
    }

    /**
     * X 官方 API v2 基础网关地址
     */
    public static final String X_OFFICIAL_API_BASE_URL = "https://api.x.com/2";

    /**
     * 单账号最小轮询间隔（秒）
     */
    public static final int MIN_POLL_INTERVAL_SECONDS = 15;

    /**
     * 单账号最大轮询间隔（秒）：24 小时
     */
    public static final int MAX_POLL_INTERVAL_SECONDS = 86400;

    /**
     * 最大轮询并发上限
     */
    public static final int MAX_ALLOWED_CONCURRENCY = 100;

    /**
     * 单轮单个账号最大翻页页数（防止超长历史阻塞线程池，超出部分走断点续传）
     */
    public static final int MAX_PAGES_PER_POLL_RUN = 5;

    /**
     * 单页拉取推文条数
     */
    public static final int PAGE_FETCH_MAX_RESULTS = 20;

    /**
     * 原帖截图最大自动重试次数
     */
    public static final int SCREENSHOT_MAX_ATTEMPTS = 3;

    /**
     * 凭据类型：官方 API Bearer Token
     */
    public static final String CREDENTIAL_TYPE_BEARER = "app_bearer";

    /**
     * 凭据类型：twscrape 浏览器 Cookie
     */
    public static final String CREDENTIAL_TYPE_TWSCRAPE = "twscrape_cookie";

    /**
     * 凭据获取方式：浏览器 Cookie 导入
     */
    public static final String ACQUISITION_BROWSER_COOKIE = "browser_cookie";

    /**
     * 截图存储子目录名
     */
    public static final String SCREENSHOT_SUB_DIR = "tweet-screenshots";
}
