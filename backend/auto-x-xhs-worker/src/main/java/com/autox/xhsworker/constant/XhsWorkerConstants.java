package com.autox.xhsworker.constant;

import java.util.List;
import java.util.Set;

/**
 * 小红书独立执行器架构、DOM 选择器、截图校验与回调退避常量类
 * <p>
 * 遵循项目“零硬编码字符串与零魔法值”规范，所有创作者中心 DOM 选择器、安全验证文案、
 * X 原帖截图尺寸边界、持久化 JSON 键名及退避阈值均统一收敛于本类。
 */
public final class XhsWorkerConstants {

    private XhsWorkerConstants() {
    }

    // ==================== 1. Web 路由与线程执行器常量 ====================

    /**
     * 内部任务执行异步线程池 Bean 名称
     */
    public static final String JOB_EXECUTOR_BEAN_NAME = "xhsJobTaskExecutor";

    /**
     * 后台任务执行线程名称前缀
     */
    public static final String JOB_THREAD_NAME_PREFIX = "xhs-job-exec-";

    /**
     * 浏览器会话专属单线程执行器名称前缀
     */
    public static final String BROWSER_LEASE_THREAD_PREFIX = "xhs-browser-lease-";

    /**
     * 内部令牌拦截路径模式：/v1/**
     */
    public static final String INTERCEPT_V1_PATTERN = "/v1/**";

    /**
     * 内部令牌拦截路径模式：/api/**
     */
    public static final String INTERCEPT_API_PATTERN = "/api/**";

    /**
     * 健康检查控制器基础路径
     */
    public static final String HEALTH_BASE_PATH = "/health";

    /**
     * 存活探针子路径
     */
    public static final String HEALTH_LIVE_SUB_PATH = "/live";

    /**
     * 就绪探针子路径
     */
    public static final String HEALTH_READY_SUB_PATH = "/ready";

    /**
     * 健康检查状态值：正常
     */
    public static final String HEALTH_STATUS_OK = "ok";

    /**
     * 健康检查状态值：未就绪
     */
    public static final String HEALTH_STATUS_NOT_READY = "not_ready";

    /**
     * 执行器降级状态标识
     */
    public static final String WORKER_STATUS_DEGRADED = "degraded";

    // ==================== 2. 本地持久化目录与文件命名常量 ====================

    /**
     * 管理员专属浏览器资料子目录名
     */
    public static final String USERS_SUB_DIR = "users";

    /**
     * 公共无登录态截图浏览器资料子目录名
     */
    public static final String PUBLIC_SUB_DIR = "public";

    /**
     * Playwright 持久化用户数据目录名
     */
    public static final String BROWSER_PROFILE_DIR_NAME = "browser-profile";

    /**
     * 浏览器配置目录已注入 Cookie 版本标记文件名
     */
    public static final String COOKIE_VERSION_FILE_NAME = ".browser-profile-cookie-version";

    /**
     * 临时解码上传图片子目录名
     */
    public static final String UPLOADS_SUB_DIR = "uploads";

    /**
     * 采集完成的 X 原帖截图临时产物子目录名
     */
    public static final String SCREENSHOTS_SUB_DIR = "screenshots";

    /**
     * 小红书安全验证二维码缓存子目录名
     */
    public static final String VERIFICATION_SUB_DIR = "verification";

    /**
     * 标准 PNG 文件扩展名
     */
    public static final String PNG_EXTENSION = ".png";

    /**
     * 默认上传图片文件扩展名
     */
    public static final String DEFAULT_IMAGE_EXTENSION = ".jpg";

    /**
     * Data URI PNG Base64 前缀
     */
    public static final String DATA_URI_PNG_PREFIX = "data:image/png;base64,";

    /**
     * 二维码图片版本号截取 SHA-256 前缀长度
     */
    public static final int QR_VERSION_PREFIX_LENGTH = 16;

    // ==================== 3. 小红书 Cookie 与创作者中心页面常量 ====================

    /**
     * 小红书设备/会话标识 Cookie 名：a1
     */
    public static final String COOKIE_NAME_A1 = "a1";

    /**
     * 小红书登录会话标识 Cookie 名：web_session
     */
    public static final String COOKIE_NAME_WEB_SESSION = "web_session";

    /**
     * Cookie 默认根路径
     */
    public static final String COOKIE_PATH_ROOT = "/";

    /**
     * 默认浏览器语言区域
     */
    public static final String DEFAULT_BROWSER_LOCALE = "zh-CN";

    /**
     * 创作者中心默认视口宽度
     */
    public static final int CREATOR_VIEWPORT_WIDTH = 1440;

    /**
     * 创作者中心默认视口高度
     */
    public static final int CREATOR_VIEWPORT_HEIGHT = 960;

    /**
     * 小红书创作者中心主机名
     */
    public static final String CREATOR_HOST = "creator.xiaohongshu.com";

    /**
     * 小红书域名后缀匹配标识
     */
    public static final String XHS_DOMAIN_SUFFIX = "xiaohongshu.com";

    /**
     * 小红书 CDN 域名后缀匹配标识
     */
    public static final String XHS_CDN_DOMAIN_SUFFIX = "xhscdn.com";

    /**
     * 登录重定向路径关键字
     */
    public static final String LOGIN_PATH_KEYWORD = "/login";

    /**
     * 图文发布页面路径前缀
     */
    public static final String PUBLISH_PAGE_PATH = "/publish/publish";

    /**
     * 图文发布模式 URL 查询参数片段
     */
    public static final String PUBLISH_TARGET_IMAGE_QUERY = "target=image";

    /**
     * 小红书公开笔记详情链接前缀
     */
    public static final String EXPLORE_NOTE_URL_PREFIX = "https://www.xiaohongshu.com/explore/";

    /**
     * 小红书安全扫码验证特定 HTTP 响应状态码
     */
    public static final int HTTP_STATUS_SECURITY_VERIFICATION = 461;

    /**
     * 小红书 24 位十六进制笔记 ID 提取正则
     */
    public static final String XHS_NOTE_ID_REGEX = "(?:explore|discovery/item|note)/([a-fA-F0-9]{24})";

    /**
     * 合法任务 ID 格式正则（仅允许字母、数字、下划线与连字符，防止路径穿越）
     */
    public static final String VALID_JOB_ID_REGEX = "^[A-Za-z0-9_-]{1,64}$";

    // ==================== 4. 小红书创作者中心 DOM 选择器常量 ====================

    /**
     * 图文上传文件输入框候选选择器列表（按精确度从高到低排列）
     */
    public static final List<String> IMAGE_INPUT_SELECTORS = List.of(
            "input.upload-input",
            "input[type=\"file\"][accept*=\"image\"]",
            "input[type=\"file\"][accept*=\".jpg\"]",
            "input[type=\"file\"]"
    );

    /**
     * 图片文件输入框 accept 属性匹配特征列表
     */
    public static final List<String> IMAGE_ACCEPT_MARKERS = List.of(
            "image/",
            ".jpg",
            ".jpeg",
            ".png",
            ".webp",
            ".heic"
    );

    /**
     * 已上传图片预览节点聚合 CSS 选择器
     */
    public static final String UPLOAD_PREVIEW_IMG_SELECTOR =
            "[class*=\"image-preview\"] img, [class*=\"img-preview\"] img, "
                    + "[class*=\"preview-item\"] img, [class*=\"cover\"] img, "
                    + "[class*=\"img-list\"] img, [class*=\"image-list\"] img, "
                    + "[class*=\"upload\"] img";

    /**
     * 图片上传加载中指示器 CSS 选择器
     */
    public static final String UPLOAD_LOADING_SELECTOR =
            "[aria-busy=\"true\"], [class*=\"upload\"][class*=\"loading\"], "
                    + "[class*=\"upload\"] [class*=\"loading\"], "
                    + "[class*=\"upload\"] [class*=\"progress\"], "
                    + "[class*=\"upload\"] [class*=\"spinner\"]";

    /**
     * 笔记标题输入框候选选择器列表
     */
    public static final List<String> TITLE_INPUT_SELECTORS = List.of(
            "div.d-input input",
            "input[placeholder*=\"填写标题\"]",
            "input[placeholder*=\"标题\"]",
            "input[class*=\"title\"]",
            "textarea[class*=\"title\"]"
    );

    /**
     * 笔记正文富文本编辑器候选选择器列表（兼容 TipTap ProseMirror、Quill 与标准 contenteditable）
     */
    public static final List<String> CONTENT_EDITOR_SELECTORS = List.of(
            "div.tiptap.ProseMirror, div.ProseMirror, div.ql-editor",
            "[contenteditable][data-placeholder*=\"正文\"]",
            "[contenteditable][aria-label*=\"正文\"]",
            "div[role=\"textbox\"][contenteditable=\"true\"]"
    );

    /**
     * 发布提交按钮候选选择器列表
     */
    public static final List<String> PUBLISH_BUTTON_SELECTORS = List.of(
            ".publish-page-publish-btn button.bg-red",
            "button:text-is(\"发布\")",
            "button:has-text(\"立即发布\")",
            "[role=\"button\"]:text-is(\"发布\")",
            "[class*=\"publish-btn\"]",
            "xhs-publish-btn[is-publish=\"true\"]",
            "xhs-publish-btn:not([is-publish])"
    );

    /**
     * 安全验证弹窗定位文本选择器列表
     */
    public static final List<String> VERIFICATION_TEXT_SELECTORS = List.of(
            "text=扫码验证",
            "text=账号安全",
            "text=Scan to verify",
            "text=Scan with logged-in",
            "text=QR code expires"
    );

    /**
     * 页面正文触发安全验证的文本关键词列表（小写比对）
     */
    public static final List<String> VERIFICATION_TEXT_KEYWORDS = List.of(
            "scan to verify",
            "scan with logged-in",
            "qr code expires",
            "扫码验证",
            "账号安全"
    );

    /**
     * 二维码图形容器候选选择器列表
     */
    public static final List<String> QR_ELEMENT_SELECTORS = List.of(
            "[class*=\"qrcode\"]",
            "[class*=\"qr-code\"]",
            "[class*=\"verify\"] canvas",
            "[class*=\"verify\"] img",
            "[role=\"dialog\"]"
    );

    /**
     * 页面错误与轻提示反馈节点选择器
     */
    public static final String PAGE_FEEDBACK_SELECTOR =
            "[role=\"alert\"], [class*=\"toast\"], [class*=\"message\"], "
                    + "[class*=\"error\"], [class*=\"fail\"], [class*=\"tip\"]";

    /**
     * 平台明确拒绝发布的校验错误关键词列表
     */
    public static final List<String> PLATFORM_VALIDATION_REJECT_KEYWORDS = List.of(
            "最多支持",
            "不能超过",
            "字数超出",
            "标题不能为空",
            "请先上传图片",
            "文件格式不支持"
    );

    /**
     * 图片上传失败提示关键词列表
     */
    public static final List<String> IMAGE_UPLOAD_FAIL_KEYWORDS = List.of(
            "上传失败",
            "处理失败",
            "文件格式不支持"
    );

    /**
     * 发布成功页面 URL 或文案特征关键词列表
     */
    public static final List<String> PUBLISH_SUCCESS_URL_MARKERS = List.of(
            "published=true",
            "/publish/success",
            "/creator/notes",
            "/new/note-manager"
    );

    /**
     * 发布成功页面文本特征关键词列表
     */
    public static final List<String> PUBLISH_SUCCESS_TEXT_MARKERS = List.of(
            "发布成功",
            "笔记已发布",
            "已发布成功"
    );

    // ==================== 5. X（Twitter）公开原帖截图常量 ====================

    /**
     * X 原帖固定规范链接模板
     */
    public static final String X_CANONICAL_URL_TEMPLATE = "https://x.com/%s/status/%s";

    /**
     * X 允许的合法官方域名集合
     */
    public static final Set<String> X_ALLOWED_HOSTS = Set.of(
            "x.com",
            "www.x.com",
            "twitter.com",
            "www.twitter.com"
    );

    /**
     * X 合法用户名正则（1~15 位字母、数字或下划线）
     */
    public static final String X_USERNAME_REGEX = "^[A-Za-z0-9_]{1,15}$";

    /**
     * X 合法状态 ID 正则（1~32 位纯数字）
     */
    public static final String X_TWEET_ID_REGEX = "^[0-9]{1,32}$";

    /**
     * X 原帖 DOM 根节点选择器
     */
    public static final String X_ARTICLE_SELECTOR = "article";

    /**
     * X 长推文“显示更多”展开按钮选择器
     */
    public static final String X_SHOW_MORE_LINK_SELECTOR = "[data-testid=\"tweet-text-show-more-link\"]";

    /**
     * X 截图时隐藏顶部悬浮导航栏的临时样式
     */
    public static final String X_HIDE_BANNER_STYLE = "header[role=\"banner\"] { visibility: hidden !important; }";

    /**
     * X 公开帖采集视口宽度（像素）
     */
    public static final int X_VIEWPORT_WIDTH = 1280;

    /**
     * X 公开帖采集视口高度（像素）
     */
    public static final int X_VIEWPORT_HEIGHT = 1000;

    /**
     * X 原帖截图 PNG 最大允许字节数（8 MB）
     */
    public static final int X_MAX_PNG_BYTES = 8 * 1024 * 1024;

    /**
     * PNG 头部（8 字节签名 + IHDR 块）最小合法字节数
     */
    public static final int X_MIN_PNG_BYTES = 33;

    /**
     * X 原帖 `<article>` 截图最大允许宽度（像素）
     */
    public static final int X_MAX_CAPTURE_WIDTH = 2000;

    /**
     * X 原帖 `<article>` 截图最大允许高度（像素）
     */
    public static final int X_MAX_CAPTURE_HEIGHT = 16000;

    /**
     * X 原帖最大允许期望媒体数量
     */
    public static final int X_MAX_EXPECTED_MEDIA_COUNT = 20;

    /**
     * X 原帖懒加载分段滚动步长（像素）
     */
    public static final int X_LAZY_SCROLL_STEP_PX = 800;

    /**
     * X 原帖采集总超时时间（毫秒）
     */
    public static final long X_CAPTURE_TIMEOUT_MS = 65_000L;

    /**
     * X 页面导航超时时间（毫秒）
     */
    public static final double X_NAVIGATION_TIMEOUT_MS = 30_000D;

    /**
     * X 元素截图操作超时时间（毫秒）
     */
    public static final double X_SCREENSHOT_TIMEOUT_MS = 15_000D;

    // ==================== 6. 执行超时、租约续期与回调退避常量 ====================

    /**
     * 创作者中心页面导航超时（毫秒）
     */
    public static final double CREATOR_NAVIGATION_TIMEOUT_MS = 60_000D;

    /**
     * 等待图片文件上传控件出现超时（毫秒）
     */
    public static final long IMAGE_INPUT_WAIT_TIMEOUT_MS = 45_000L;

    /**
     * 等待全部图片上传与预览渲染完成超时（毫秒）
     */
    public static final long IMAGE_UPLOAD_WAIT_TIMEOUT_MS = 120_000L;

    /**
     * 图片上传就绪后的页面稳定观察窗口（毫秒）
     */
    public static final long IMAGE_UPLOAD_SETTLE_MS = 2_500L;

    /**
     * 等待标题输入框出现超时（毫秒）
     */
    public static final long TITLE_INPUT_WAIT_TIMEOUT_MS = 45_000L;

    /**
     * 等待正文富文本编辑器可写并完成校验超时（毫秒）
     */
    public static final long CONTENT_EDITOR_WAIT_TIMEOUT_MS = 45_000L;

    /**
     * 正文编辑器填写最大重试次数
     */
    public static final int CONTENT_FILL_MAX_ATTEMPTS = 3;

    /**
     * 等待发布按钮可点击超时（毫秒）
     */
    public static final long PUBLISH_BUTTON_WAIT_TIMEOUT_MS = 15_000L;

    /**
     * 点击发布后等待平台响应结果超时（毫秒）
     */
    public static final long PUBLISH_RESULT_WAIT_TIMEOUT_MS = 60_000L;

    /**
     * 触发扫码验证后延长等待管理员扫码超时（毫秒）
     */
    public static final long VERIFICATION_WAIT_TIMEOUT_MS = 90_000L;

    /**
     * 扫码验证弹窗消失后的页面稳定等待时间（毫秒）
     */
    public static final long VERIFICATION_SETTLE_MS = 4_000L;

    /**
     * 单次发布流程允许扫码后重新点击发布的最大次数
     */
    public static final int MAX_VERIFICATION_RETRIES = 2;

    /**
     * DOM 轮询检查间隔（毫秒）
     */
    public static final long DOM_POLL_INTERVAL_MS = 350L;

    /**
     * 任务持久租约在超时时间之外的冗余缓冲秒数
     */
    public static final long JOB_LEASE_GRACE_SECONDS = 60L;

    /**
     * 运行中任务租约定时续期间隔（毫秒）
     */
    public static final long LEASE_RENEW_INTERVAL_MS = 15_000L;

    /**
     * 完成回调调度器固定扫描间隔（毫秒）：5 秒
     */
    public static final long CALLBACK_SCAN_INTERVAL_MS = 5_000L;

    /**
     * 单轮回调扫描最大批处理条数
     */
    public static final int CALLBACK_BATCH_LIMIT = 50;

    /**
     * 完成回调指数退避最大间隔（秒）：300 秒
     */
    public static final long CALLBACK_MAX_BACKOFF_SECONDS = 300L;

    /**
     * 完成回调指数退避最大幂次上限（2^8 = 256 秒，随后封顶 300 秒）
     */
    public static final int CALLBACK_MAX_EXPONENT = 8;

    /**
     * 临时截图文件本地磁盘保留时长（秒）：30 分钟
     */
    public static final long ARTIFACT_RETENTION_SECONDS = 1_800L;

    /**
     * 错误信息最大持久化截断长度
     */
    public static final int MAX_ERROR_MESSAGE_LENGTH = 1000;

    // ==================== 7. browser_job_results.data JSON 字段键名常量 ====================

    public static final String DATA_KEY_OPERATION = "operation";
    public static final String DATA_KEY_MESSAGE = "message";
    public static final String DATA_KEY_FAILURE_CONFIRMED = "failure_confirmed";
    public static final String DATA_KEY_PUBLISHED_URL = "published_url";
    public static final String DATA_KEY_URL = "url";
    public static final String DATA_KEY_NOTE_ID = "note_id";
    public static final String DATA_KEY_RESULT = "result";
    public static final String DATA_KEY_SUCCESS = "success";
    public static final String DATA_KEY_SCREENSHOT_READY = "screenshot_ready";
    public static final String DATA_KEY_SIZE_BYTES = "size_bytes";
    public static final String DATA_KEY_SHA256 = "sha256";
    public static final String DATA_KEY_WIDTH = "width";
    public static final String DATA_KEY_HEIGHT = "height";
    public static final String DATA_KEY_CANONICAL_URL = "canonical_url";
    public static final String DATA_KEY_AUTHOR_USERNAME = "author_username";
    public static final String DATA_KEY_CAPTURED_AT = "captured_at";
    public static final String DATA_KEY_ARTIFACT_FILE = "artifact_file";
}
