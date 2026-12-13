package com.autox.common.constant;

/**
 * 小红书与浏览器执行器相关常量类
 */
public final class XhsConstants {

    private XhsConstants() {
    }

    /**
     * 小红书笔记标题最大长度
     */
    public static final int NOTE_TITLE_MAX_LENGTH = 20;

    /**
     * 小红书笔记正文最大长度
     */
    public static final int NOTE_CONTENT_MAX_LENGTH = 1000;

    /**
     * 小红书单篇图文最大上传图片张数
     */
    public static final int NOTE_MAX_IMAGES = 18;

    /**
     * 浏览器任务结果命名空间：小红书业务层
     */
    public static final String NAMESPACE_XHS = "xhs";

    /**
     * 浏览器任务结果命名空间：浏览器执行层
     */
    public static final String NAMESPACE_BROWSER = "camoufox";

    /**
     * 公共无登录态 X 原帖截图固定虚拟管理员 ID
     */
    public static final int PUBLIC_BROWSER_ADMIN_ID = Integer.MAX_VALUE;

    /**
     * 小红书创作者中心图文发布页面地址
     */
    public static final String CREATOR_PUBLISH_URL =
            "https://creator.xiaohongshu.com/publish/publish?from=tab_switch&target=image";

    /**
     * 小红书 Cookie 作用域域名
     */
    public static final String XHS_COOKIE_DOMAIN = ".xiaohongshu.com";

    /**
     * 默认任务执行超时时间（秒）
     */
    public static final int DEFAULT_JOB_TIMEOUT_SECONDS = 300;
}
