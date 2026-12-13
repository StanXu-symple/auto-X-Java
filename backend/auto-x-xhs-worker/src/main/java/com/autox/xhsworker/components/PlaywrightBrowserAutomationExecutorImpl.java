package com.autox.xhsworker.components;

import com.autox.api.vo.XhsVerificationVO;
import com.autox.common.components.CredentialCipherComponent;
import com.autox.common.constant.XhsConstants;
import com.autox.common.enums.ErrorCodeEnum;
import com.autox.common.exception.BusinessException;
import com.autox.xhsworker.config.XhsWorkerProperties;
import com.autox.xhsworker.constant.XhsWorkerConstants;
import com.autox.xhsworker.dto.XTweetCaptureResultDTO;
import com.autox.xhsworker.dto.XhsPublishExecutionResultDTO;
import com.autox.xhsworker.enums.BrowserEngineTypeEnum;
import com.autox.xhsworker.enums.XhsFailureStageEnum;
import com.autox.xhsworker.exception.XhsJobExecutionException;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Frame;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.Response;
import com.microsoft.playwright.options.BoundingBox;
import com.microsoft.playwright.options.Cookie;
import com.microsoft.playwright.options.ScreenshotAnimations;
import com.microsoft.playwright.options.ScreenshotScale;
import com.microsoft.playwright.options.ScreenshotType;
import com.microsoft.playwright.options.WaitUntilState;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.text.Normalizer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 基于 Playwright for Java 的持久化浏览器自动化执行器实现类
 * <p>
 * 核心工程设计说明：
 * 1. 线程亲和性保障：Playwright Java 同步实例不支持跨线程并发调用。本实现为池内每个 {@link BrowserLease}
 *    绑定专属单线程执行器（{@link Executors#newSingleThreadExecutor}），确保 {@code Playwright.create()}、
 *    持久化上下文启动、页面交互与关闭动作 100% 在同一物理线程内串行完成。
 * 2. 有界会话池与并发门控：通过 {@code concurrencySemaphore} 限制全局并发浏览器任务数，通过 {@code poolLock}
 *    维护按 {@code adminId} 索引的持久化上下文池；当池满时按 LRU（最近最少使用）策略淘汰空闲会话，保留磁盘资料目录。
 * 3. 发布前后异常边界隔离：显式维护 {@code publishSubmitted} 原子状态栅栏。在点击“发布”按钮前的任何异常
 *    （如 Cookie 失效重定向至登录页、上传控件超时、正文编辑器校验不通过）均标记为 {@link XhsFailureStageEnum#PRE_SUBMIT}
 *    （即 {@code failureConfirmed = true}，允许安全重试）；一旦即将触发发布点击动作，立即将栅栏置为已提交，
 *    此后若发生超时、网络抖动或浏览器崩溃且未获得平台明确拒绝，统一归类为 {@link XhsFailureStageEnum#POST_SUBMIT_AMBIGUOUS}
 *    （即 {@code uncertain} 状态），彻底防止自动重发导致小红书重复发帖。
 * 4. X 公开原帖防串帖截图：优先复用池内空闲浏览器上下文（或公共无 Cookie 上下文）开启独立临时标签页，
 *    通过 DOM 脚本同时校验作者账号、指向目标 {@code tweetId} 的自身时间戳链接（排除引用卡片与回复区）及规范化正文，
 *    分段滚动触发懒加载媒体并校验字体就绪后对目标 {@code <article>} 独立截图，解析 PNG IHDR 头校验像素尺寸。
 */
@Slf4j
@Component
public class PlaywrightBrowserAutomationExecutorImpl implements BrowserAutomationExecutor {

    private static final Pattern NOTE_ID_PATTERN = Pattern.compile(XhsWorkerConstants.XHS_NOTE_ID_REGEX);
    private static final Pattern X_USERNAME_PATTERN = Pattern.compile(XhsWorkerConstants.X_USERNAME_REGEX);
    private static final Pattern X_TWEET_ID_PATTERN = Pattern.compile(XhsWorkerConstants.X_TWEET_ID_REGEX);
    private static final Pattern X_STATUS_PATH_PATTERN = Pattern.compile("^/([A-Za-z0-9_]{1,15})/status/([0-9]{1,32})/?$");
    private static final Pattern HTTP_URL_PATTERN = Pattern.compile("https?://\\S+", Pattern.CASE_INSENSITIVE);
    private static final Pattern ZERO_WIDTH_CHAR_PATTERN =
            Pattern.compile("[\\u200b-\\u200f\\u202a-\\u202e\\u2060-\\u2069\\ufeff]");
    private static final Pattern SENSITIVE_LOG_PATTERN = Pattern.compile(
            "(?i)\\b(a1|web_session|cookie|authorization|token)\\b([\"']?\\s*[:=]\\s*[\"']?)([^\\s,;\"'}]+)"
    );

    /**
     * 标准 PNG 8 字节文件头魔数
     */
    private static final byte[] PNG_SIGNATURE = new byte[]{
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    };

    /**
     * X 页面 `<article>` 列表身份提取 JS 脚本（兼容新版无 data-testid 公开页面与标准页面，严格排除嵌套引用卡片）
     */
    private static final String X_ARTICLE_EXTRACT_JS = """
            () => {
              const xURL = value => {
                try {
                  const u = new URL(value, location.href);
                  return u.protocol === 'https:' && !u.username && !u.password && !u.port
                    && ['x.com','www.x.com','twitter.com','www.twitter.com'].includes(u.hostname)
                    ? u : null;
                } catch (_) { return null; }
              };
              const statusURL = a => {
                const u = xURL(a.href);
                const match = u?.pathname.match(/^(\\/[A-Za-z0-9_]{1,15}\\/status\\/[0-9]{1,32})(?:\\/history)?\\/?$/);
                if (!match) return null;
                u.pathname = match[1];
                return u.href;
              };
              const own = (article, el) => {
                if (el.closest('article') !== article) return false;
                for (let node = el; node && node !== article; node = node.parentElement) {
                  if (node.dataset && node.dataset.testid === 'quoteTweet') return false;
                  if (node.hasAttribute('data-engagement-action')) return false;
                  if (node.getAttribute('role') === 'link' && node.tagName !== 'A') return false;
                  if (node !== el && node.tagName === 'A' && statusURL(node)) return false;
                }
                return true;
              };
              const textOf = el => {
                const clone = el.cloneNode(true);
                for (const node of clone.querySelectorAll('script,style,svg')) node.remove();
                for (const br of clone.querySelectorAll('br')) br.replaceWith('\\n');
                for (const img of clone.querySelectorAll('img[alt]')) img.replaceWith(img.alt);
                return clone.textContent || '';
              };
              const timestampText = value => {
                const text = value.replace(/\\s+/g, ' ').trim();
                const hasClock = /\\b\\d{1,2}:\\d{2}\\b/.test(text);
                const months = 'Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?|'
                  + 'Jul(?:y)?|Aug(?:ust)?|Sep(?:t(?:ember)?)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?';
                const hasDate = /\\b(?:19|20)\\d{2}\\b/.test(text)
                  || new RegExp('\\\\b(?:' + months + ')\\\\b', 'i').test(text)
                  || /\\b\\d{1,4}[.\\/-]\\d{1,2}(?:[.\\/-]\\d{1,4})?\\b/.test(text)
                  || /\\b\\d{4}\\s*年\\s*\\d{1,2}\\s*月(?:\\s*\\d{1,2}\\s*日)?/.test(text);
                return hasClock && hasDate;
              };
              const outbound = a => {
                try {
                  const u = new URL(a.href);
                  return !['x.com','www.x.com','twitter.com','www.twitter.com'].includes(u.hostname)
                    || a.target === '_blank' || !!(a.dataset && a.dataset.expandedUrl)
                    || u.pathname.startsWith('/i/redirect');
                } catch (_) { return false; }
              };
              return [...document.querySelectorAll('article')].map((article, index) => {
                if (article.parentElement && article.parentElement.closest('article')) {
                  return { index, username: '', timeUrls: [], text: '' };
                }
                const elements = selector => [...article.querySelectorAll(selector)].filter(el => own(article, el));
                const legacyText = elements('[data-testid="tweetText"]');
                const publicText = elements('div[dir="auto"]').filter(el =>
                  !el.closest('a,button,[data-testid="User-Name"]')
                  && !(el.parentElement && el.parentElement.closest('div[dir="auto"]')));
                const textNodes = legacyText.length ? legacyText : publicText;
                const nameNode = elements('[data-testid="User-Name"]')[0];
                let username = '';
                if (nameNode) {
                  for (const a of [...nameNode.querySelectorAll('a[href]')].filter(el => own(article, el))) {
                    const match = xURL(a.href)?.pathname.match(/^\\/([A-Za-z0-9_]{1,15})\\/?$/);
                    if (match) { username = match[1]; break; }
                  }
                } else {
                  for (const a of elements('a[href]')) {
                    if (textNodes.some(el => el.contains(a))) continue;
                    const match = xURL(a.href)?.pathname.match(/^\\/([A-Za-z0-9_]{1,15})\\/?$/);
                    if (match && textOf(a).trim().toLowerCase() === '@' + match[1].toLowerCase()) {
                      username = match[1]; break;
                    }
                  }
                }
                const text = textNodes.map(el => {
                  const clone = el.cloneNode(true);
                  for (const a of clone.querySelectorAll('a[href]')) {
                    if (outbound(a)) a.remove();
                  }
                  return textOf(clone);
                }).join('\\n');
                const timeUrls = elements('a[href]').filter(a => statusURL(a)
                  && !textNodes.some(el => el.contains(a))
                  && (a.querySelector('time') || (a.hasAttribute('data-base-ui-tooltip-trigger')
                    && timestampText(textOf(a)) && !a.querySelector('img,svg')))).map(statusURL);
                return { index, username, timeUrls, text };
              });
            }
            """;

    /**
     * X 目标 `<article>` 媒体附件与网页字体加载完成状态校验 JS 脚本
     */
    private static final String X_ARTICLE_MEDIA_READY_JS = """
            article => {
              const xURL = value => {
                try {
                  const u = new URL(value, location.href);
                  return u.protocol === 'https:' && ['x.com','www.x.com','twitter.com','www.twitter.com'].includes(u.hostname)
                    ? u : null;
                } catch (_) { return null; }
              };
              const own = (root, el) => {
                if (el.closest('article') !== root) return false;
                for (let node = el; node && node !== root; node = node.parentElement) {
                  if (node.dataset && node.dataset.testid === 'quoteTweet') return false;
                  if (node.getAttribute('role') === 'link' && node.tagName !== 'A') return false;
                }
                return true;
              };
              const images = [...article.querySelectorAll('img[src]')];
              const videos = [...article.querySelectorAll('video')];
              const photos = images.filter(img => {
                if (!own(article, img)) return false;
                if (img.closest('[data-testid="tweetPhoto"]')) return true;
                const link = img.closest('a[href]');
                if (link) {
                  const url = xURL(link.href);
                  if (!url || !/^\\/[A-Za-z0-9_]{1,15}\\/status\\/[0-9]+\\/photo\\/[1-4]$/.test(url.pathname)) {
                    return false;
                  }
                }
                try {
                  const url = new URL(img.currentSrc || img.src);
                  return url.protocol === 'https:' && url.hostname === 'pbs.twimg.com'
                    && url.pathname.startsWith('/media/');
                } catch (_) { return false; }
              });
              const videoReady = video => {
                try { video.pause(); } catch (_) {}
                if (video.readyState >= 2) return true;
                if (!video.poster) return false;
                return true;
              };
              return {
                mediaCount: photos.length + videos.filter(v => own(article, v)).length,
                ready: images.every(img => img.complete && img.naturalWidth > 0) && videos.every(videoReady),
                fontsReady: !document.fonts || document.fonts.status === 'loaded'
              };
            }
            """;

    /**
     * X 页面是否存在登录墙或模态遮挡弹框检查 JS 脚本
     */
    private static final String X_DIALOG_OBSTRUCTION_JS = """
            () => [...document.querySelectorAll('[role="dialog"], [aria-modal="true"]')].some(el => {
              const style = getComputedStyle(el);
              const bounds = el.getBoundingClientRect();
              return el.getAttribute('aria-hidden') !== 'true'
                && style.display !== 'none'
                && style.visibility !== 'hidden'
                && Number(style.opacity) !== 0
                && bounds.width > 0 && bounds.height > 0;
            })
            """;

    private final XhsWorkerProperties workerProperties;
    private final CredentialCipherComponent cipherComponent;
    private final Semaphore concurrencySemaphore;
    private final ReentrantLock poolLock = new ReentrantLock();
    private final Condition poolCondition = poolLock.newCondition();

    /**
     * 按管理员 ID 索引的持久化浏览器租约池（公共无 Cookie 截图会话使用 XhsConstants.PUBLIC_BROWSER_ADMIN_ID）
     */
    private final Map<Integer, BrowserLease> browserLeases = new HashMap<>();

    /**
     * 按管理员 ID 缓存的实时安全验证二维码快照
     */
    private final Map<Integer, CachedVerificationQr> verificationQrCache = new ConcurrentHashMap<>();

    private volatile boolean shuttingDown = false;
    private volatile Boolean cachedRuntimeInstalled = null;
    private volatile long lastRuntimeCheckEpochMs = 0L;

    public PlaywrightBrowserAutomationExecutorImpl(XhsWorkerProperties workerProperties,
                                                   CredentialCipherComponent cipherComponent) {
        this.workerProperties = workerProperties;
        this.cipherComponent = cipherComponent;
        this.concurrencySemaphore = new Semaphore(workerProperties.normalizedMaxConcurrency(), true);
    }

    @Override
    public boolean verifyRuntimeInstalled() {
        if (shuttingDown) {
            return false;
        }
        long nowMs = System.currentTimeMillis();
        Boolean cached = cachedRuntimeInstalled;
        if (cached != null && (nowMs - lastRuntimeCheckEpochMs) < 60_000L) {
            return cached;
        }
        boolean installed = probePlaywrightBinary();
        cachedRuntimeInstalled = installed;
        lastRuntimeCheckEpochMs = nowMs;
        return installed;
    }

    @Override
    public void saveLoginCookies(int adminId, String a1Cookie, String webSessionCookie, int cookieVersion) {
        acquireGlobalConcurrencySlot();
        BrowserLease lease = null;
        boolean shouldDiscard = false;
        try {
            clearVerificationQr(adminId);
            lease = acquireAdminLease(adminId, cookieVersion);
            final BrowserLease currentLease = lease;
            runOnLeaseThread(currentLease, () -> {
                ensurePersistentContextStarted(currentLease);
                injectXiaohongshuCookies(currentLease, a1Cookie, webSessionCookie, cookieVersion, true);
                return null;
            });
            log.info("小红书持久化浏览器登录态注入成功: adminId={}, cookieVersion={}", adminId, cookieVersion);
        } catch (XhsJobExecutionException ex) {
            shouldDiscard = ex.isDiscardContext();
            throw ex;
        } catch (Exception ex) {
            shouldDiscard = true;
            throw new XhsJobExecutionException(
                    XhsFailureStageEnum.PRE_SUBMIT,
                    "保存小红书持久化浏览器登录态失败: " + sanitizeDiagnosticText(ex.getMessage()),
                    ex,
                    true
            );
        } finally {
            finishLeaseUsage(lease, shouldDiscard);
            concurrencySemaphore.release();
        }
    }

    @Override
    public XhsPublishExecutionResultDTO publishImageNote(int adminId,
                                                         String a1Cookie,
                                                         String webSessionCookie,
                                                         int cookieVersion,
                                                         String title,
                                                         String content,
                                                         List<Path> imagePaths) {
        validatePreSubmitInputs(title, content, imagePaths);
        acquireGlobalConcurrencySlot();
        BrowserLease lease = null;
        boolean shouldDiscard = false;
        try {
            clearVerificationQr(adminId);
            lease = acquireAdminLease(adminId, cookieVersion);
            final BrowserLease currentLease = lease;
            return runOnLeaseThread(currentLease, () -> executePublishOnBrowserThread(
                    currentLease, adminId, a1Cookie, webSessionCookie, cookieVersion, title, content, imagePaths
            ));
        } catch (XhsJobExecutionException ex) {
            shouldDiscard = ex.isDiscardContext();
            throw ex;
        } catch (Exception ex) {
            shouldDiscard = true;
            throw new XhsJobExecutionException(
                    XhsFailureStageEnum.PRE_SUBMIT,
                    "浏览器发布执行器异常: " + sanitizeDiagnosticText(ex.getMessage()),
                    ex,
                    true
            );
        } finally {
            clearVerificationQr(adminId);
            finishLeaseUsage(lease, shouldDiscard);
            concurrencySemaphore.release();
        }
    }

    @Override
    public XTweetCaptureResultDTO capturePublicXTweet(String tweetId,
                                                      String username,
                                                      String expectedText,
                                                      int expectedMediaCount) {
        String canonicalUrl = buildValidatedCanonicalTweetUrl(tweetId, username);
        if (expectedMediaCount < 0 || expectedMediaCount > XhsWorkerConstants.X_MAX_EXPECTED_MEDIA_COUNT) {
            throw new XhsJobExecutionException(XhsFailureStageEnum.PRE_SUBMIT, "X 原帖期望媒体数量超出合法范围");
        }
        acquireGlobalConcurrencySlot();
        BrowserLease lease = null;
        boolean shouldDiscard = false;
        try {
            lease = acquirePublicOrIdleLeaseForCapture();
            final BrowserLease currentLease = lease;
            return runOnLeaseThread(currentLease, () -> executeXTweetCaptureOnBrowserThread(
                    currentLease, canonicalUrl, tweetId, username, expectedText, expectedMediaCount
            ));
        } catch (XhsJobExecutionException ex) {
            shouldDiscard = ex.isDiscardContext();
            throw ex;
        } catch (Exception ex) {
            shouldDiscard = true;
            throw new XhsJobExecutionException(
                    XhsFailureStageEnum.PRE_SUBMIT,
                    "X 原帖浏览器截图执行异常: " + sanitizeDiagnosticText(ex.getMessage()),
                    ex,
                    true
            );
        } finally {
            finishLeaseUsage(lease, shouldDiscard);
            concurrencySemaphore.release();
        }
    }

    @Override
    public XhsVerificationVO getVerificationQr(int adminId, String clientVersion) {
        CachedVerificationQr cached = verificationQrCache.get(adminId);
        if (cached == null) {
            return XhsVerificationVO.builder()
                    .required(false)
                    .image(null)
                    .version(null)
                    .build();
        }
        boolean unchanged = clientVersion != null && clientVersion.equals(cached.version());
        return XhsVerificationVO.builder()
                .required(true)
                .version(cached.version())
                .image(unchanged ? null : cached.dataUri())
                .build();
    }

    @Override
    public boolean recycleAdminContext(int adminId) {
        BrowserLease removed;
        poolLock.lock();
        try {
            BrowserLease existing = browserLeases.get(adminId);
            if (existing == null) {
                return false;
            }
            if (existing.busy) {
                throw new BusinessException(
                        ErrorCodeEnum.CONFLICT,
                        "当前管理员存在正在执行中的浏览器任务，请等待完成后再回收实例"
                );
            }
            removed = browserLeases.remove(adminId);
            poolCondition.signalAll();
        } finally {
            poolLock.unlock();
        }
        clearVerificationQr(adminId);
        closeLeaseQuietly(removed);
        log.info("已回收管理员持久化浏览器实例（保留磁盘用户资料目录）: adminId={}", adminId);
        return true;
    }

    /**
     * 服务优雅停机时关闭所有驻留的 Playwright 持久化浏览器上下文与专属线程
     */
    @PreDestroy
    public void shutdownPool() {
        List<BrowserLease> toClose;
        poolLock.lock();
        try {
            shuttingDown = true;
            toClose = new ArrayList<>(browserLeases.values());
            browserLeases.clear();
            poolCondition.signalAll();
        } finally {
            poolLock.unlock();
        }
        for (BrowserLease lease : toClose) {
            closeLeaseQuietly(lease);
        }
        verificationQrCache.clear();
    }

    // ==================== 小红书图文发布核心流程（在专属浏览器线程内执行） ====================

    /**
     * 在专属浏览器线程内执行完整的小红书创作者中心图文发布与二维码安全验证流程
     */
    private XhsPublishExecutionResultDTO executePublishOnBrowserThread(BrowserLease lease,
                                                                       int adminId,
                                                                       String a1Cookie,
                                                                       String webSessionCookie,
                                                                       int cookieVersion,
                                                                       String title,
                                                                       String content,
                                                                       List<Path> imagePaths) {
        // 关键防重状态栅栏：记录是否已触达“点击发布按钮”动作
        AtomicBoolean publishSubmitted = new AtomicBoolean(false);
        AtomicInteger lastPublishHttpStatus = new AtomicInteger(0);
        AtomicBoolean securityHttp461Observed = new AtomicBoolean(false);
        AtomicInteger uploadedNetworkCount = new AtomicInteger(0);

        Page page = null;
        Consumer<Response> responseWatcher = null;
        try {
            // 步骤 1：启动或复用持久化上下文并同步最新版本的管理员小红书 Cookie
            ensurePersistentContextStarted(lease);
            injectXiaohongshuCookies(lease, a1Cookie, webSessionCookie, cookieVersion, false);
            page = obtainWorkingPage(lease);

            // 步骤 2：挂载网络响应监听器，实时感知图片 CDN 上传进度、发布接口响应与 HTTP 461 安全扫码拦截
            responseWatcher = response -> inspectXiaohongshuNetworkResponse(
                    response, uploadedNetworkCount, lastPublishHttpStatus, securityHttp461Observed
            );
            page.onResponse(responseWatcher);

            // 步骤 3：导航至小红书创作者中心图文发布页，并校验是否因登录失效被重定向至 /login
            navigateToCreatorPublishPage(page);

            // 步骤 4：定位图文文件上传控件并批量注入本地解码后的临时图片文件
            Locator fileInput = waitForImageFileInput(page);
            Path[] fileArray = imagePaths.toArray(new Path[0]);
            fileInput.setInputFiles(fileArray);
            log.info("小红书图文图片已注入上传控件，等待上传与预览稳定: adminId={}, imageCount={}",
                    adminId, fileArray.length);
            waitForImagesUploadedAndPreviewReady(page, fileArray.length, uploadedNetworkCount);

            // 步骤 5：填写笔记标题与富文本正文，并在点击发布前二次核对正文内容与控件焦点
            Locator titleInput = waitForFirstVisibleLocator(
                    page, XhsWorkerConstants.TITLE_INPUT_SELECTORS, XhsWorkerConstants.TITLE_INPUT_WAIT_TIMEOUT_MS
            );
            if (titleInput == null) {
                throw new XhsJobExecutionException(
                        XhsFailureStageEnum.PRE_SUBMIT,
                        "图片上传完成后未找到笔记标题输入框，尚未点击发布"
                );
            }
            titleInput.fill(title);

            if (content != null && !content.isBlank()) {
                fillAndVerifyRichTextContent(page, content);
                // 正文富文本重绘可能导致标题输入框重新挂载，重新定位并轻点聚焦以触发页面表单校验
                Locator refreshedTitle = waitForFirstVisibleLocator(
                        page, XhsWorkerConstants.TITLE_INPUT_SELECTORS, 5_000L
                );
                if (refreshedTitle == null) {
                    throw new XhsJobExecutionException(
                            XhsFailureStageEnum.PRE_SUBMIT,
                            "正文填写后标题输入框不可见，尚未点击发布"
                    );
                }
                clickLocatorSafely(refreshedTitle);
            }

            // 步骤 6：等待发布按钮进入可点击激活状态，做发布前最后一次正文一致性校验
            Locator publishButton = waitForEnabledPublishButton(page, XhsWorkerConstants.PUBLISH_BUTTON_WAIT_TIMEOUT_MS);
            if (publishButton == null) {
                String feedback = extractVisiblePageFeedback(page);
                String reason = (feedback != null && !feedback.isBlank())
                        ? "发布按钮不可点击，页面提示：" + feedback
                        : "发布按钮未激活或不可见，尚未点击发布";
                throw new XhsJobExecutionException(XhsFailureStageEnum.PRE_SUBMIT, reason);
            }
            if (content != null && !content.isBlank() && !verifyEditorContentMatches(page, content)) {
                throw new XhsJobExecutionException(
                        XhsFailureStageEnum.PRE_SUBMIT,
                        "发布前检测到富文本正文内容与预期不一致，已中止点击发布"
                );
            }

            // 步骤 7：跨过提交防重栅栏！必须在触发点击动作前将 publishSubmitted 置为 true，
            // 因为即使 click() 在底层派发鼠标事件后抛出等待超时，发布请求也可能已发出至小红书服务端。
            publishSubmitted.set(true);
            clickLocatorSafely(publishButton);
            log.info("已触发小红书创作者中心发布按钮点击: adminId={}", adminId);

            // 步骤 8：轮询等待发布成功跳转、平台表单校验提示或 HTTP 461 账号安全扫码验证二维码
            return awaitPublishOutcomeWithQrSupport(
                    page, publishButton, adminId, lastPublishHttpStatus, securityHttp461Observed
            );
        } catch (XhsJobExecutionException ex) {
            throw ex;
        } catch (Exception ex) {
            // 根据提交栅栏精确分类：未点击发布前一律为明确失败（可重试），点击发布后一律为不确定态（防重发）
            XhsFailureStageEnum stage = publishSubmitted.get()
                    ? XhsFailureStageEnum.POST_SUBMIT_AMBIGUOUS
                    : XhsFailureStageEnum.PRE_SUBMIT;
            String prefix = publishSubmitted.get()
                    ? "点击发布后浏览器执行中断，平台最终发布结果待核对，请勿自动重发: "
                    : "点击发布前页面执行失败: ";
            throw new XhsJobExecutionException(stage, prefix + sanitizeDiagnosticText(ex.getMessage()), ex, true);
        } finally {
            if (page != null && responseWatcher != null) {
                try {
                    page.offResponse(responseWatcher);
                } catch (Exception ignored) {
                    // 忽略移除监听器时的连接关闭异常
                }
            }
        }
    }

    /**
     * 导航到小红书创作者中心图文发布页并校验登录态是否有效
     */
    private void navigateToCreatorPublishPage(Page page) {
        try {
            page.navigate(
                    XhsConstants.CREATOR_PUBLISH_URL,
                    new Page.NavigateOptions()
                            .setWaitUntil(WaitUntilState.DOMCONTENTLOADED)
                            .setTimeout(XhsWorkerConstants.CREATOR_NAVIGATION_TIMEOUT_MS)
            );
        } catch (Exception ex) {
            throw new XhsJobExecutionException(
                    XhsFailureStageEnum.PRE_SUBMIT,
                    "小红书创作者中心图文页加载超时或网络不可达，尚未开始上传图片",
                    ex,
                    true
            );
        }
        String currentUrl = Objects.toString(page.url(), "");
        if (isCreatorLoginRedirect(page, currentUrl)) {
            throw new XhsJobExecutionException(
                    XhsFailureStageEnum.PRE_SUBMIT,
                    "小红书创作者中心登录态已失效（页面重定向至登录页），请更新 Cookie 登录态"
            );
        }
        if (!currentUrl.contains(XhsWorkerConstants.PUBLISH_PAGE_PATH)
                || !currentUrl.contains(XhsWorkerConstants.PUBLISH_TARGET_IMAGE_QUERY)) {
            log.warn("创作者中心当前 URL 未显式携带图文参数，继续等待上传控件确认: url={}", sanitizeUrlForLog(currentUrl));
        }
    }

    /**
     * 等待图片文件上传 `<input type="file">` 出现，期间持续检测异步登录失效跳转
     */
    private Locator waitForImageFileInput(Page page) {
        long deadlineMs = System.currentTimeMillis() + XhsWorkerConstants.IMAGE_INPUT_WAIT_TIMEOUT_MS;
        while (System.currentTimeMillis() < deadlineMs) {
            if (isCreatorLoginRedirect(page, page.url())) {
                throw new XhsJobExecutionException(
                        XhsFailureStageEnum.PRE_SUBMIT,
                        "等待上传控件期间小红书登录态失效并跳转登录页，请重新保存 Cookie"
                );
            }
            Locator matched = findImageFileInputLocator(page);
            if (matched != null) {
                return matched;
            }
            page.waitForTimeout(XhsWorkerConstants.DOM_POLL_INTERVAL_MS);
        }
        throw new XhsJobExecutionException(
                XhsFailureStageEnum.PRE_SUBMIT,
                "等待小红书图文上传文件输入框超时，尚未上传图片或点击发布"
        );
    }

    /**
     * 从主文档及子 Frame 中查找接受图片类型的文件上传输入框
     */
    private Locator findImageFileInputLocator(Page page) {
        Locator singleFallback = null;
        int totalCandidates = 0;
        for (Frame frame : collectSearchFrames(page)) {
            for (String selector : XhsWorkerConstants.IMAGE_INPUT_SELECTORS) {
                try {
                    Locator candidates = frame.locator(selector);
                    int count = candidates.count();
                    for (int i = 0; i < count; i++) {
                        Locator candidate = candidates.nth(i);
                        totalCandidates++;
                        if (singleFallback == null) {
                            singleFallback = candidate;
                        }
                        String accept = Objects.toString(candidate.getAttribute("accept"), "")
                                .toLowerCase(Locale.ROOT);
                        if (containsAnyMarker(accept, XhsWorkerConstants.IMAGE_ACCEPT_MARKERS)) {
                            return candidate;
                        }
                    }
                } catch (Exception ignored) {
                    // 忽略动态卸载的 Frame 查询异常
                }
            }
        }
        return totalCandidates == 1 ? singleFallback : null;
    }

    /**
     * 等待所有已注入的图片在小红书创作者中心完成上传、预览图渲染且无错误提示
     */
    private void waitForImagesUploadedAndPreviewReady(Page page,
                                                      int expectedCount,
                                                      AtomicInteger uploadedNetworkCount) {
        long deadlineMs = System.currentTimeMillis() + XhsWorkerConstants.IMAGE_UPLOAD_WAIT_TIMEOUT_MS;
        long readySinceMs = 0L;

        while (System.currentTimeMillis() < deadlineMs) {
            String feedback = extractVisiblePageFeedback(page);
            if (feedback != null && containsAnyMarker(feedback, XhsWorkerConstants.IMAGE_UPLOAD_FAIL_KEYWORDS)) {
                throw new XhsJobExecutionException(
                        XhsFailureStageEnum.PRE_SUBMIT,
                        "小红书图片上传失败，页面提示：" + feedback
                );
            }

            boolean networkSatisfied = uploadedNetworkCount.get() >= expectedCount;
            boolean domEditorAndPreviewsReady = isUploadDomReady(page, expectedCount);
            if (networkSatisfied || domEditorAndPreviewsReady) {
                if (readySinceMs == 0L) {
                    readySinceMs = System.currentTimeMillis();
                } else if (System.currentTimeMillis() - readySinceMs >= XhsWorkerConstants.IMAGE_UPLOAD_SETTLE_MS) {
                    return;
                }
            } else {
                readySinceMs = 0L;
            }
            page.waitForTimeout(XhsWorkerConstants.DOM_POLL_INTERVAL_MS);
        }

        throw new XhsJobExecutionException(
                XhsFailureStageEnum.PRE_SUBMIT,
                "等待小红书图片上传与预览渲染超时（已完成网络确认 " + uploadedNetworkCount.get() + "/" + expectedCount + "），尚未点击发布"
        );
    }

    /**
     * 检查创作者中心页面是否已展示标题框、正文框且预览图片加载完成、无加载中动画
     */
    private boolean isUploadDomReady(Page page, int expectedCount) {
        Locator title = findFirstVisibleLocator(page, XhsWorkerConstants.TITLE_INPUT_SELECTORS);
        Locator editor = findWritableContentEditor(page);
        if (title == null || editor == null) {
            return false;
        }
        try {
            Locator loading = page.locator(XhsWorkerConstants.UPLOAD_LOADING_SELECTOR);
            for (int i = 0; i < loading.count(); i++) {
                if (isLocatorVisible(loading.nth(i))) {
                    return false;
                }
            }
            Locator previews = page.locator(XhsWorkerConstants.UPLOAD_PREVIEW_IMG_SELECTOR);
            int readyPreviewCount = 0;
            int total = previews.count();
            for (int i = 0; i < total; i++) {
                Locator img = previews.nth(i);
                if (isLocatorVisible(img)) {
                    Object loaded = img.evaluate("el => Boolean(el.complete && el.naturalWidth > 0)");
                    if (Boolean.TRUE.equals(loaded)) {
                        readyPreviewCount++;
                    }
                }
            }
            return readyPreviewCount >= expectedCount;
        } catch (Exception ex) {
            return false;
        }
    }

    /**
     * 定位可写的小红书富文本正文编辑器（ProseMirror / Quill / contenteditable），填入正文并校验文本一致性
     */
    private void fillAndVerifyRichTextContent(Page page, String content) {
        long deadlineMs = System.currentTimeMillis() + XhsWorkerConstants.CONTENT_EDITOR_WAIT_TIMEOUT_MS;
        int attempts = 0;

        while (attempts < XhsWorkerConstants.CONTENT_FILL_MAX_ATTEMPTS && System.currentTimeMillis() < deadlineMs) {
            Locator editor = findWritableContentEditor(page);
            if (editor == null) {
                page.waitForTimeout(XhsWorkerConstants.DOM_POLL_INTERVAL_MS);
                continue;
            }
            attempts++;
            try {
                editor.click(new Locator.ClickOptions().setTimeout(5_000D));
                // 点击可能触发富文本组件激活替换，重新获取最新可写句柄
                Locator activeEditor = findWritableContentEditor(page);
                if (activeEditor == null) {
                    continue;
                }
                if (attempts < XhsWorkerConstants.CONTENT_FILL_MAX_ATTEMPTS) {
                    activeEditor.fill(content, new Locator.FillOptions().setTimeout(5_000D));
                } else {
                    // 最后一次尝试使用全选 + 键盘文本插入兜底，避免富文本拦截 fill 事件且绝不重复追加残余内容
                    activeEditor.press("ControlOrMeta+A", new Locator.PressOptions().setTimeout(3_000D));
                    page.keyboard().insertText(content);
                }
                page.waitForTimeout(300D);
                if (verifyEditorContentMatches(page, content)) {
                    return;
                }
            } catch (Exception ex) {
                // 不在日志或异常中输出完整文章正文内容
                log.warn("小红书正文编辑器第 {} 次填写尝试未通过校验: errorType={}",
                        attempts, ex.getClass().getSimpleName());
            }
            page.waitForTimeout(250D);
        }

        throw new XhsJobExecutionException(
                XhsFailureStageEnum.PRE_SUBMIT,
                "小红书正文富文本编辑器未就绪或内容校验失败，尚未点击发布"
        );
    }

    /**
     * 查找当前页面上唯一明确可写的富文本正文编辑器（避免误写入搜索框或隐藏副本）
     */
    private Locator findWritableContentEditor(Page page) {
        for (String selector : XhsWorkerConstants.CONTENT_EDITOR_SELECTORS) {
            List<Locator> readyEditors = new ArrayList<>();
            for (Frame frame : collectSearchFrames(page)) {
                try {
                    Locator candidates = frame.locator(selector);
                    int count = candidates.count();
                    for (int i = 0; i < count; i++) {
                        Locator candidate = candidates.nth(i);
                        if (isLocatorVisible(candidate) && candidate.isEnabled() && candidate.isEditable()) {
                            Object editableFlag = candidate.evaluate(
                                    "el => Boolean(el.isContentEditable && !el.hasAttribute('readonly') "
                                            + "&& el.getAttribute('aria-readonly') !== 'true')"
                            );
                            if (Boolean.TRUE.equals(editableFlag)) {
                                readyEditors.add(candidate);
                            }
                        }
                    }
                } catch (Exception ignored) {
                    // 忽略单个候选查询异常
                }
            }
            if (readyEditors.size() == 1) {
                return readyEditors.get(0);
            }
        }
        return null;
    }

    /**
     * 校验富文本编辑器内的实际文本与目标正文在规范化空白字符后完全一致
     */
    private boolean verifyEditorContentMatches(Page page, String expectedContent) {
        Locator editor = findWritableContentEditor(page);
        if (editor == null) {
            return false;
        }
        try {
            String actual = editor.innerText(new Locator.InnerTextOptions().setTimeout(2_000D));
            return normalizeWhitespace(expectedContent).equals(normalizeWhitespace(actual));
        } catch (Exception ex) {
            return false;
        }
    }

    /**
     * 等待发布按钮处于可见且未禁用、未加载中状态
     */
    private Locator waitForEnabledPublishButton(Page page, long timeoutMs) {
        long deadlineMs = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadlineMs) {
            for (String selector : XhsWorkerConstants.PUBLISH_BUTTON_SELECTORS) {
                for (Frame frame : collectSearchFrames(page)) {
                    try {
                        Locator buttons = frame.locator(selector);
                        int count = buttons.count();
                        for (int i = 0; i < count; i++) {
                            Locator btn = buttons.nth(i);
                            if (!isLocatorVisible(btn)) {
                                continue;
                            }
                            String disabled = btn.getAttribute("disabled");
                            String ariaDisabled = btn.getAttribute("aria-disabled");
                            String submitDisabled = btn.getAttribute("submit-disabled");
                            String submitLoading = btn.getAttribute("submit-loading");
                            if (disabled == null
                                    && !"true".equalsIgnoreCase(ariaDisabled)
                                    && !"true".equalsIgnoreCase(submitDisabled)
                                    && !"true".equalsIgnoreCase(submitLoading)) {
                                return btn;
                            }
                        }
                    } catch (Exception ignored) {
                        // 忽略不可达 Frame
                    }
                }
            }
            page.waitForTimeout(XhsWorkerConstants.DOM_POLL_INTERVAL_MS);
        }
        return null;
    }

    /**
     * 点击发布按钮后的结果轮询状态机：
     * 1. 检测 URL 跳转、24 位笔记 ID 提取与发布成功提示文案；
     * 2. 检测 HTTP 461 或页面弹出的账号安全扫码验证二维码，实时截图并按 SHA-256 版本号缓存供管理员轮询扫码；
     * 3. 当管理员完成扫码、二维码弹窗消失稳定后自动重走点击发布动作（最多 2 次）；
     * 4. 严格区分平台明确拒绝（failed + failureConfirmed=true）与结果未知超时（uncertain）。
     */
    private XhsPublishExecutionResultDTO awaitPublishOutcomeWithQrSupport(Page page,
                                                                          Locator initialPublishButton,
                                                                          int adminId,
                                                                          AtomicInteger lastPublishHttpStatus,
                                                                          AtomicBoolean securityHttp461Observed) {
        long deadlineMs = System.currentTimeMillis() + XhsWorkerConstants.PUBLISH_RESULT_WAIT_TIMEOUT_MS;
        boolean qrCapturedInCurrentRound = false;
        long qrDisappearedSinceMs = 0L;
        int verificationRetries = 0;
        String lastFeedback = "";

        while (System.currentTimeMillis() < deadlineMs) {
            String currentUrl = Objects.toString(page.url(), "");
            String bodyText = safeBodyText(page);
            String noteId = extractNoteIdFromUrlOrDom(page, currentUrl);

            // 1. 判断是否已明确发布成功
            if (isPublishSucceeded(currentUrl, bodyText, noteId, lastPublishHttpStatus.get(), securityHttp461Observed.get())) {
                clearVerificationQr(adminId);
                String publishedUrl = resolveValidatedPublishedUrl(currentUrl, noteId);
                log.info("小红书图文笔记发布确认成功: adminId={}, noteId={}, publishedUrl={}",
                        adminId, noteId != null ? noteId : "-", publishedUrl != null ? publishedUrl : "-");
                return XhsPublishExecutionResultDTO.builder()
                        .success(true)
                        .noteId(noteId)
                        .publishedUrl(publishedUrl)
                        .message("小红书图文笔记发布成功")
                        .build();
            }

            // 2. 检测是否触发了安全扫码验证二维码
            boolean qrVisible = isSecurityVerificationVisible(page, bodyText, securityHttp461Observed.get());
            if (qrVisible) {
                qrDisappearedSinceMs = 0L;
                boolean captured = captureAndCacheVerificationQr(page, adminId);
                if (captured && !qrCapturedInCurrentRound) {
                    qrCapturedInCurrentRound = true;
                    long extendedDeadline = System.currentTimeMillis() + XhsWorkerConstants.VERIFICATION_WAIT_TIMEOUT_MS;
                    deadlineMs = Math.max(deadlineMs, extendedDeadline);
                    log.warn("小红书触发账号安全扫码验证，已缓存最新二维码等待管理员扫码: adminId={}", adminId);
                }
            } else if (qrCapturedInCurrentRound) {
                // 二维码曾经出现且现已消失：等待短暂稳定窗口后自动重新点击发布按钮完成提交
                if (qrDisappearedSinceMs == 0L) {
                    qrDisappearedSinceMs = System.currentTimeMillis();
                } else if (System.currentTimeMillis() - qrDisappearedSinceMs >= XhsWorkerConstants.VERIFICATION_SETTLE_MS
                        && verificationRetries < XhsWorkerConstants.MAX_VERIFICATION_RETRIES) {
                    clearVerificationQr(adminId);
                    securityHttp461Observed.set(false);
                    lastPublishHttpStatus.set(0);
                    qrCapturedInCurrentRound = false;
                    qrDisappearedSinceMs = 0L;
                    verificationRetries++;

                    Locator retryButton = waitForEnabledPublishButton(page, 5_000L);
                    Locator targetButton = retryButton != null ? retryButton : initialPublishButton;
                    clickLocatorSafely(targetButton);
                    deadlineMs = Math.max(
                            deadlineMs,
                            System.currentTimeMillis() + XhsWorkerConstants.PUBLISH_RESULT_WAIT_TIMEOUT_MS
                    );
                    log.info("小红书安全验证二维码已通过并消失，自动触发第 {} 次发布重提: adminId={}",
                            verificationRetries, adminId);
                }
            }

            // 3. 检测页面是否弹出了明确的平台规则校验拒绝（如字数超限、图片格式拒绝）
            String feedback = extractVisiblePageFeedback(page);
            if (feedback != null && !feedback.isBlank()) {
                lastFeedback = feedback;
                if (containsAnyMarker(feedback, XhsWorkerConstants.PLATFORM_VALIDATION_REJECT_KEYWORDS)) {
                    clearVerificationQr(adminId);
                    throw new XhsJobExecutionException(
                            XhsFailureStageEnum.PLATFORM_REJECTED,
                            "小红书平台页面校验未通过：" + feedback
                    );
                }
            }

            page.waitForTimeout(500D);
        }

        // 超时收尾判定：若仍卡在扫码验证界面未完成扫码，平台明确拦截了本次发布（返回 461 未入库），属于明确失败；
        // 否则因点击已发出且无明确拒绝结论，归入 POST_SUBMIT_AMBIGUOUS（uncertain）防止重复发帖！
        if (securityHttp461Observed.get() || qrCapturedInCurrentRound) {
            clearVerificationQr(adminId);
            throw new XhsJobExecutionException(
                    XhsFailureStageEnum.PLATFORM_REJECTED,
                    "小红书要求账号安全扫码验证（HTTP 461），等待管理员扫码超时，本次未完成发布"
            );
        }

        String feedbackSuffix = lastFeedback.isBlank() ? "" : "；页面最后提示：" + lastFeedback;
        throw new XhsJobExecutionException(
                XhsFailureStageEnum.POST_SUBMIT_AMBIGUOUS,
                "点击发布按钮后等待小红书平台确认超时，结果待人工或后台核对，请勿自动重发" + feedbackSuffix
        );
    }

    /**
     * 截取当前页面上的安全验证二维码区域（找不到独立容器时回退截取可视视口），计算 SHA-256 前缀版本号并写入缓存
     */
    private boolean captureAndCacheVerificationQr(Page page, int adminId) {
        try {
            byte[] pngBytes = null;
            for (String selector : XhsWorkerConstants.QR_ELEMENT_SELECTORS) {
                Locator candidates = page.locator(selector);
                int count = candidates.count();
                for (int i = 0; i < count; i++) {
                    Locator candidate = candidates.nth(i);
                    if (isLocatorVisible(candidate)) {
                        BoundingBox box = candidate.boundingBox();
                        if (box != null && box.width >= 100 && box.height >= 100
                                && box.width <= 1000 && box.height <= 1000) {
                            pngBytes = candidate.screenshot(
                                    new Locator.ScreenshotOptions().setType(ScreenshotType.PNG).setTimeout(5_000D)
                            );
                            break;
                        }
                    }
                }
                if (pngBytes != null && pngBytes.length > 0) {
                    break;
                }
            }
            if (pngBytes == null || pngBytes.length == 0) {
                pngBytes = page.screenshot(new Page.ScreenshotOptions().setType(ScreenshotType.PNG).setFullPage(false));
            }
            if (pngBytes == null || pngBytes.length == 0) {
                return false;
            }

            String fullSha256 = sha256HexBytes(pngBytes);
            String version = fullSha256.substring(0, XhsWorkerConstants.QR_VERSION_PREFIX_LENGTH);
            CachedVerificationQr existing = verificationQrCache.get(adminId);
            if (existing != null && version.equals(existing.version())) {
                return true;
            }

            String dataUri = XhsWorkerConstants.DATA_URI_PNG_PREFIX
                    + Base64.getEncoder().encodeToString(pngBytes);
            verificationQrCache.put(adminId, new CachedVerificationQr(version, dataUri, Instant.now()));
            persistVerificationQrToDiskQuietly(adminId, pngBytes);
            return true;
        } catch (Exception ex) {
            log.debug("截取小红书安全验证二维码暂未成功: adminId={}, reason={}",
                    adminId, sanitizeDiagnosticText(ex.getMessage()));
            return false;
        }
    }

    /**
     * 将安全验证二维码同步落盘至临时产物目录，便于运维排障与审计清理
     */
    private void persistVerificationQrToDiskQuietly(int adminId, byte[] pngBytes) {
        try {
            Path dir = Paths.get(workerProperties.getArtifactTempDir(), XhsWorkerConstants.VERIFICATION_SUB_DIR)
                    .toAbsolutePath().normalize();
            Files.createDirectories(dir);
            Path qrFile = dir.resolve("admin-" + adminId + XhsWorkerConstants.PNG_EXTENSION).normalize();
            if (qrFile.startsWith(dir)) {
                Files.write(qrFile, pngBytes);
            }
        } catch (Exception ignored) {
            // 磁盘副本为尽力而为，内存缓存已保证轮询接口高可用
        }
    }

    /**
     * 清理指定管理员的安全验证二维码内存与磁盘缓存
     */
    private void clearVerificationQr(int adminId) {
        verificationQrCache.remove(adminId);
        try {
            Path dir = Paths.get(workerProperties.getArtifactTempDir(), XhsWorkerConstants.VERIFICATION_SUB_DIR)
                    .toAbsolutePath().normalize();
            Path qrFile = dir.resolve("admin-" + adminId + XhsWorkerConstants.PNG_EXTENSION).normalize();
            if (qrFile.startsWith(dir)) {
                Files.deleteIfExists(qrFile);
            }
        } catch (Exception ignored) {
            // 忽略磁盘删除异常
        }
    }

    // ==================== X（Twitter）公开原帖 DOM 校验截图流程 ====================

    /**
     * 在隔离的临时标签页中加载目标 X 公开原帖，完成四重防串帖校验后截取 `<article>` 并解析 PNG 头尺寸：
     * 1. URL 校验：确保导航未跳转到登录墙或其他推文；
     * 2. 身份校验：在顶层 `<article>` 中核对归属作者 `@username` 与自身状态时间戳链接（排除引用推文与评论回复）；
     * 3. 内容与媒体校验：展开长文“显示更多”，分段滚动触发懒加载图片，核对规范化正文、媒体加载与网页字体；
     * 4. 无遮挡与尺寸校验：确认无模态登录弹窗遮挡，隐藏顶部横幅后对目标 `<article>` 截图并校验 PNG IHDR 宽高。
     */
    private XTweetCaptureResultDTO executeXTweetCaptureOnBrowserThread(BrowserLease lease,
                                                                       String canonicalUrl,
                                                                       String tweetId,
                                                                       String username,
                                                                       String expectedText,
                                                                       int expectedMediaCount) {
        Page tempPage = null;
        long deadlineMs = System.currentTimeMillis() + XhsWorkerConstants.X_CAPTURE_TIMEOUT_MS;
        try {
            ensurePersistentContextStarted(lease);
            tempPage = lease.context.newPage();
            tempPage.setViewportSize(XhsWorkerConstants.X_VIEWPORT_WIDTH, XhsWorkerConstants.X_VIEWPORT_HEIGHT);
            tempPage.setDefaultTimeout(10_000D);

            Response response = tempPage.navigate(
                    canonicalUrl,
                    new Page.NavigateOptions()
                            .setWaitUntil(WaitUntilState.DOMCONTENTLOADED)
                            .setTimeout(XhsWorkerConstants.X_NAVIGATION_TIMEOUT_MS)
            );
            if (!matchesCanonicalXTweetUrl(tempPage.url(), tweetId, username)) {
                throw new XhsJobExecutionException(
                        XhsFailureStageEnum.PRE_SUBMIT,
                        "X 页面导航未到达目标原帖（可能触发登录重定向或账号变更）"
                );
            }
            if (response != null && response.status() == 404) {
                throw new XhsJobExecutionException(
                        XhsFailureStageEnum.PRE_SUBMIT,
                        "请求的 X 原帖返回 HTTP 404（原帖不存在或已删除）"
                );
            }

            // 轮询等待目标 <article> 渲染并唯一匹配作者与自身时间戳链接
            Integer targetIndex = null;
            List<Map<String, Object>> candidates = List.of();
            while (System.currentTimeMillis() < deadlineMs) {
                candidates = evaluateArticleCandidates(tempPage);
                targetIndex = selectMatchedTweetArticleIndex(candidates, tweetId, username);
                if (targetIndex != null) {
                    break;
                }
                tempPage.waitForTimeout(XhsWorkerConstants.DOM_POLL_INTERVAL_MS);
            }
            if (targetIndex == null) {
                throw new XhsJobExecutionException(
                        XhsFailureStageEnum.PRE_SUBMIT,
                        "未在 X 公开页面定位到身份匹配的目标原帖（可能受登录墙限制或已不可见）"
                );
            }

            Locator targetArticle = tempPage.locator(XhsWorkerConstants.X_ARTICLE_SELECTOR).nth(targetIndex);
            targetArticle.scrollIntoViewIfNeeded(new Locator.ScrollIntoViewIfNeededOptions().setTimeout(10_000D));

            // 若长推文存在“显示更多”折叠链接，点击展开完整正文
            Locator showMore = targetArticle.locator(XhsWorkerConstants.X_SHOW_MORE_LINK_SELECTOR);
            if (showMore.count() > 0) {
                showMore.first().click(new Locator.ClickOptions().setTimeout(5_000D));
            }

            // 分段滚动浏览整个 <article> 可视范围以触发 X 懒加载图片，随后回到文章顶部
            BoundingBox initialBox = targetArticle.boundingBox();
            validateArticleBoundingBox(initialBox);
            double currentScrollY = toDouble(tempPage.evaluate("() => window.scrollY"));
            double articleTop = currentScrollY + initialBox.y;
            int maxOffset = (int) Math.ceil(initialBox.height);
            for (int offset = 0; offset <= maxOffset; offset += XhsWorkerConstants.X_LAZY_SCROLL_STEP_PX) {
                tempPage.evaluate("pos => window.scrollTo(0, pos)", articleTop + offset);
                tempPage.waitForTimeout(75D);
            }
            tempPage.evaluate("pos => window.scrollTo(0, pos)", articleTop);

            // 等待正文一致性（若调用方提供了 expectedText）、媒体图片及网页字体全部就绪
            String normalizedExpected = expectedText != null ? normalizeXTweetText(expectedText) : null;
            boolean verified = false;
            while (System.currentTimeMillis() < deadlineMs) {
                candidates = evaluateArticleCandidates(tempPage);
                targetIndex = selectMatchedTweetArticleIndex(candidates, tweetId, username);
                if (targetIndex == null) {
                    throw new XhsJobExecutionException(
                            XhsFailureStageEnum.PRE_SUBMIT,
                            "渲染过程中目标 X 原帖 DOM 身份发生漂移，中止截图"
                    );
                }
                targetArticle = tempPage.locator(XhsWorkerConstants.X_ARTICLE_SELECTOR).nth(targetIndex);
                String actualText = normalizeXTweetText(Objects.toString(candidates.get(targetIndex).get("text"), ""));
                boolean textMatched = normalizedExpected == null
                        || normalizedExpected.isEmpty()
                        || normalizedExpected.equals(actualText);

                Map<String, Object> mediaState = evaluateArticleMediaState(targetArticle);
                boolean mediaReady = Boolean.TRUE.equals(mediaState.get("ready"));
                boolean fontsReady = Boolean.TRUE.equals(mediaState.get("fontsReady"));
                int mediaCount = toInt(mediaState.get("mediaCount"));

                if (textMatched && mediaReady && fontsReady && mediaCount >= expectedMediaCount) {
                    verified = true;
                    break;
                }
                tempPage.waitForTimeout(XhsWorkerConstants.DOM_POLL_INTERVAL_MS);
            }
            if (!verified) {
                throw new XhsJobExecutionException(
                        XhsFailureStageEnum.PRE_SUBMIT,
                        "X 原帖正文或媒体资源未能在限定时间内与监听推文匹配就绪"
                );
            }

            // 留出 500ms 渲染稳定期，并在截图前执行二次复核，防止前端水合（Hydration）替换节点或弹出登录遮罩
            tempPage.waitForTimeout(500D);
            candidates = evaluateArticleCandidates(tempPage);
            Integer confirmedIndex = selectMatchedTweetArticleIndex(candidates, tweetId, username);
            if (confirmedIndex == null || !matchesCanonicalXTweetUrl(tempPage.url(), tweetId, username)) {
                throw new XhsJobExecutionException(
                        XhsFailureStageEnum.PRE_SUBMIT,
                        "截图前复核发现 X 原帖身份或 URL 发生变化"
                );
            }
            if (normalizedExpected != null && !normalizedExpected.isEmpty()) {
                String finalActual = normalizeXTweetText(
                        Objects.toString(candidates.get(confirmedIndex).get("text"), "")
                );
                if (!normalizedExpected.equals(finalActual)) {
                    throw new XhsJobExecutionException(
                            XhsFailureStageEnum.PRE_SUBMIT,
                            "截图前复核发现 X 原帖正文与预期不一致"
                    );
                }
            }
            if (Boolean.TRUE.equals(tempPage.evaluate(X_DIALOG_OBSTRUCTION_JS))) {
                throw new XhsJobExecutionException(
                        XhsFailureStageEnum.PRE_SUBMIT,
                        "X 登录弹窗或模态对话框遮挡了目标原帖，拒绝生成污染截图"
                );
            }

            Locator confirmedArticle = tempPage.locator(XhsWorkerConstants.X_ARTICLE_SELECTOR).nth(confirmedIndex);
            validateArticleBoundingBox(confirmedArticle.boundingBox());

            // 截图前注入临时样式隐藏顶部悬浮导航横幅，避免遮挡长帖首部区域
            tempPage.addStyleTag(new Page.AddStyleTagOptions().setContent(XhsWorkerConstants.X_HIDE_BANNER_STYLE));
            byte[] pngBytes = confirmedArticle.screenshot(
                    new Locator.ScreenshotOptions()
                            .setType(ScreenshotType.PNG)
                            .setAnimations(ScreenshotAnimations.DISABLED)
                            .setScale(ScreenshotScale.CSS)
                            .setTimeout(XhsWorkerConstants.X_SCREENSHOT_TIMEOUT_MS)
            );
            int[] dimensions = parseAndValidatePngDimensions(pngBytes);
            String sha256 = sha256HexBytes(pngBytes);

            return XTweetCaptureResultDTO.builder()
                    .pngBytes(pngBytes)
                    .sha256(sha256)
                    .width(dimensions[0])
                    .height(dimensions[1])
                    .tweetId(tweetId)
                    .authorUsername(username)
                    .canonicalUrl(canonicalUrl)
                    .capturedAt(Instant.now())
                    .build();
        } catch (XhsJobExecutionException ex) {
            throw ex;
        } catch (Exception ex) {
            // 浏览器底层故障（如上下文崩溃）标记 discardContext=true 以便池自动清理重建
            throw new XhsJobExecutionException(
                    XhsFailureStageEnum.PRE_SUBMIT,
                    "X 原帖浏览器采集失败: " + sanitizeDiagnosticText(ex.getMessage()),
                    ex,
                    true
            );
        } finally {
            if (tempPage != null) {
                try {
                    tempPage.close();
                } catch (Exception ignored) {
                    // 忽略关闭临时标签页时的异常，确保不影响持久化上下文中的其他页面
                }
            }
        }
    }

    // ==================== 持久化浏览器上下文池与 Cookie 管理辅助方法 ====================

    /**
     * 获取全局任务并发许可
     */
    private void acquireGlobalConcurrencySlot() {
        if (shuttingDown) {
            throw new BusinessException(ErrorCodeEnum.SERVICE_UNAVAILABLE, "浏览器执行器正在关闭，暂不接受新任务");
        }
        try {
            boolean acquired = concurrencySemaphore.tryAcquire(
                    workerProperties.normalizedJobTimeoutSeconds(), TimeUnit.SECONDS
            );
            if (!acquired) {
                throw new BusinessException(ErrorCodeEnum.RATE_LIMITED, "浏览器执行器并发已满，请稍后重试");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new BusinessException(ErrorCodeEnum.SERVICE_UNAVAILABLE, "等待浏览器并发槽位被中断");
        }
    }

    /**
     * 获取或创建指定管理员专属的持久化浏览器租约（池满时自动按 LRU 淘汰空闲租约）
     */
    private BrowserLease acquireAdminLease(int adminId, int cookieVersion) {
        poolLock.lock();
        try {
            while (true) {
                if (shuttingDown) {
                    throw new BusinessException(ErrorCodeEnum.SERVICE_UNAVAILABLE, "浏览器会话池已关闭");
                }
                BrowserLease existing = browserLeases.get(adminId);
                if (existing != null) {
                    if (!existing.busy) {
                        existing.busy = true;
                        existing.cookieVersion = cookieVersion;
                        existing.lastUsedNano = System.nanoTime();
                        return existing;
                    }
                    poolCondition.awaitUninterruptibly();
                    continue;
                }

                if (browserLeases.size() < workerProperties.normalizedBrowserPoolSize()) {
                    Path profileDir = resolveProfileDir(adminId);
                    BrowserLease created = new BrowserLease(adminId, cookieVersion, profileDir);
                    created.busy = true;
                    browserLeases.put(adminId, created);
                    return created;
                }

                BrowserLease lruIdle = findLeastRecentlyUsedIdleLease();
                if (lruIdle != null) {
                    browserLeases.remove(lruIdle.adminId);
                    // 在锁外异步销毁被淘汰的空闲实例，当前先释放池名额
                    CompletableCleanup.closeAsync(this::closeLeaseQuietly, lruIdle);
                    continue;
                }
                poolCondition.awaitUninterruptibly();
            }
        } finally {
            poolLock.unlock();
        }
    }

    /**
     * 为无登录态公开 X 原帖截图获取浏览器租约：优先复用池内已启动的空闲上下文（仅开临时标签页，不触碰小红书 Cookie），
     * 若无空闲上下文且池未满则创建公共无 Cookie 上下文。
     */
    private BrowserLease acquirePublicOrIdleLeaseForCapture() {
        poolLock.lock();
        try {
            while (true) {
                if (shuttingDown) {
                    throw new BusinessException(ErrorCodeEnum.SERVICE_UNAVAILABLE, "浏览器会话池已关闭");
                }
                BrowserLease bestIdle = browserLeases.values().stream()
                        .filter(item -> !item.busy)
                        .max(Comparator
                                .comparing((BrowserLease item) -> item.context != null)
                                .thenComparingLong(item -> item.lastUsedNano))
                        .orElse(null);
                if (bestIdle != null) {
                    bestIdle.busy = true;
                    bestIdle.lastUsedNano = System.nanoTime();
                    return bestIdle;
                }
                int publicId = XhsConstants.PUBLIC_BROWSER_ADMIN_ID;
                if (browserLeases.size() < workerProperties.normalizedBrowserPoolSize()
                        && !browserLeases.containsKey(publicId)) {
                    BrowserLease publicLease = new BrowserLease(publicId, 0, resolveProfileDir(publicId));
                    publicLease.busy = true;
                    browserLeases.put(publicId, publicLease);
                    return publicLease;
                }
                poolCondition.awaitUninterruptibly();
            }
        } finally {
            poolLock.unlock();
        }
    }

    /**
     * 查找池中最近最少使用的空闲浏览器租约
     */
    private BrowserLease findLeastRecentlyUsedIdleLease() {
        return browserLeases.values().stream()
                .filter(item -> !item.busy)
                .min(Comparator.comparingLong(item -> item.lastUsedNano))
                .orElse(null);
    }

    /**
     * 任务结束时归还或销毁浏览器租约
     */
    private void finishLeaseUsage(BrowserLease lease, boolean discard) {
        if (lease == null) {
            return;
        }
        boolean detachedForClose = false;
        poolLock.lock();
        try {
            BrowserLease current = browserLeases.get(lease.adminId);
            if (current == lease) {
                if (discard) {
                    browserLeases.remove(lease.adminId);
                    detachedForClose = true;
                } else {
                    lease.busy = false;
                    lease.lastUsedNano = System.nanoTime();
                }
            } else {
                detachedForClose = true;
            }
            poolCondition.signalAll();
        } finally {
            poolLock.unlock();
        }
        if (detachedForClose) {
            closeLeaseQuietly(lease);
        }
    }

    /**
     * 在租约绑定的专属单线程上同步执行 Playwright 操作并解包原始受检/运行时异常
     */
    private <T> T runOnLeaseThread(BrowserLease lease, Callable<T> action) {
        Future<T> future = lease.singleThreadExecutor.submit(action);
        try {
            return future.get();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new XhsJobExecutionException(
                    XhsFailureStageEnum.POST_SUBMIT_AMBIGUOUS,
                    "浏览器专属线程等待被中断",
                    ex,
                    true
            );
        } catch (ExecutionException ex) {
            Throwable cause = ex.getCause();
            if (cause instanceof XhsJobExecutionException jobEx) {
                throw jobEx;
            }
            if (cause instanceof BusinessException bizEx) {
                throw bizEx;
            }
            throw new XhsJobExecutionException(
                    XhsFailureStageEnum.PRE_SUBMIT,
                    sanitizeDiagnosticText(cause != null ? cause.getMessage() : ex.getMessage()),
                    cause,
                    true
            );
        }
    }

    /**
     * 确保当前租约已在其专属线程内创建 Playwright 与持久化 BrowserContext
     */
    private void ensurePersistentContextStarted(BrowserLease lease) throws Exception {
        if (lease.playwright != null && lease.context != null) {
            return;
        }
        closeContextResourcesOnOwnerThread(lease);
        Files.createDirectories(lease.profileDir);

        Playwright playwright = Playwright.create();
        BrowserType browserType = selectBrowserType(playwright);
        BrowserType.LaunchPersistentContextOptions launchOptions = new BrowserType.LaunchPersistentContextOptions()
                .setHeadless(workerProperties.isHeadless())
                .setLocale(XhsWorkerConstants.DEFAULT_BROWSER_LOCALE)
                .setViewportSize(
                        XhsWorkerConstants.CREATOR_VIEWPORT_WIDTH,
                        XhsWorkerConstants.CREATOR_VIEWPORT_HEIGHT
                );
        if (BrowserEngineTypeEnum.fromCode(workerProperties.getBrowserEngine()) == BrowserEngineTypeEnum.CHROMIUM) {
            launchOptions.setArgs(List.of("--disable-blink-features=AutomationControlled", "--no-sandbox"));
        }

        BrowserContext context = browserType.launchPersistentContext(lease.profileDir, launchOptions);
        lease.playwright = playwright;
        lease.context = context;
        cachedRuntimeInstalled = true;
        lastRuntimeCheckEpochMs = System.currentTimeMillis();
    }

    /**
     * 向持久化浏览器上下文注入 `.xiaohongshu.com` 作用域下的 `a1` 与 `web_session` Cookie，
     * 并通过磁盘版本标记文件避免同版本重复覆盖。
     */
    private void injectXiaohongshuCookies(BrowserLease lease,
                                          String a1Cookie,
                                          String webSessionCookie,
                                          int cookieVersion,
                                          boolean forceInject) throws Exception {
        if (a1Cookie == null || a1Cookie.isBlank() || webSessionCookie == null || webSessionCookie.isBlank()) {
            throw new XhsJobExecutionException(
                    XhsFailureStageEnum.PRE_SUBMIT,
                    "小红书登录 Cookie（a1 或 web_session）为空，尚未执行发布"
            );
        }
        Path versionFile = lease.profileDir.getParent().resolve(XhsWorkerConstants.COOKIE_VERSION_FILE_NAME);
        Integer seededVersion = readSeededCookieVersion(versionFile);

        boolean hasRequiredCookies = hasExistingXhsCookies(lease.context);
        if (forceInject || !Objects.equals(seededVersion, cookieVersion) || !hasRequiredCookies) {
            Cookie a1 = new Cookie(XhsWorkerConstants.COOKIE_NAME_A1, a1Cookie.trim())
                    .setDomain(XhsConstants.XHS_COOKIE_DOMAIN)
                    .setPath(XhsWorkerConstants.COOKIE_PATH_ROOT);
            Cookie webSession = new Cookie(XhsWorkerConstants.COOKIE_NAME_WEB_SESSION, webSessionCookie.trim())
                    .setDomain(XhsConstants.XHS_COOKIE_DOMAIN)
                    .setPath(XhsWorkerConstants.COOKIE_PATH_ROOT);
            lease.context.addCookies(List.of(a1, webSession));
            Files.createDirectories(versionFile.getParent());
            Files.writeString(versionFile, String.valueOf(cookieVersion), StandardCharsets.US_ASCII);
        }
    }

    /**
     * 检查持久化上下文中是否已同时包含小红书 `a1` 与 `web_session` Cookie
     */
    private boolean hasExistingXhsCookies(BrowserContext context) {
        boolean foundA1 = false;
        boolean foundWebSession = false;
        for (Cookie cookie : context.cookies()) {
            String domain = Objects.toString(cookie.domain, "").toLowerCase(Locale.ROOT);
            if (!domain.endsWith(XhsWorkerConstants.XHS_DOMAIN_SUFFIX)) {
                continue;
            }
            if (XhsWorkerConstants.COOKIE_NAME_A1.equals(cookie.name)) {
                foundA1 = true;
            } else if (XhsWorkerConstants.COOKIE_NAME_WEB_SESSION.equals(cookie.name)) {
                foundWebSession = true;
            }
        }
        return foundA1 && foundWebSession;
    }

    /**
     * 获取或新建小红书发布主工作标签页
     */
    private Page obtainWorkingPage(BrowserLease lease) {
        if (lease.primaryPage != null && !lease.primaryPage.isClosed()) {
            return lease.primaryPage;
        }
        List<Page> existingPages = lease.context.pages();
        for (Page existing : existingPages) {
            if (!existing.isClosed()) {
                lease.primaryPage = existing;
                return existing;
            }
        }
        lease.primaryPage = lease.context.newPage();
        return lease.primaryPage;
    }

    /**
     * 解析管理员或公共无状态会话对应的持久化目录路径
     */
    private Path resolveProfileDir(int adminId) {
        Path root = Paths.get(workerProperties.getProfileRootDir()).toAbsolutePath().normalize();
        if (adminId == XhsConstants.PUBLIC_BROWSER_ADMIN_ID) {
            return root.resolve(XhsWorkerConstants.PUBLIC_SUB_DIR)
                    .resolve(XhsWorkerConstants.BROWSER_PROFILE_DIR_NAME)
                    .normalize();
        }
        return root.resolve(XhsWorkerConstants.USERS_SUB_DIR)
                .resolve(String.valueOf(adminId))
                .resolve(XhsWorkerConstants.BROWSER_PROFILE_DIR_NAME)
                .normalize();
    }

    /**
     * 在专属线程内安全关闭 Playwright 上下文并关停该单线程池
     */
    private void closeLeaseQuietly(BrowserLease lease) {
        if (lease == null) {
            return;
        }
        try {
            if (!lease.singleThreadExecutor.isShutdown()) {
                Future<?> closeFuture = lease.singleThreadExecutor.submit(
                        () -> closeContextResourcesOnOwnerThread(lease)
                );
                closeFuture.get(10, TimeUnit.SECONDS);
            }
        } catch (Exception ex) {
            log.debug("关闭持久化浏览器实例时忽略清理异常: adminId={}, reason={}",
                    lease.adminId, sanitizeDiagnosticText(ex.getMessage()));
        } finally {
            lease.singleThreadExecutor.shutdownNow();
        }
    }

    /**
     * 在创建该 Playwright 实例的同一线程上释放 BrowserContext 与 Playwright 驱动
     */
    private void closeContextResourcesOnOwnerThread(BrowserLease lease) {
        lease.primaryPage = null;
        if (lease.context != null) {
            try {
                lease.context.close();
            } catch (Exception ignored) {
                // 忽略底层连接已断开异常
            }
            lease.context = null;
        }
        if (lease.playwright != null) {
            try {
                lease.playwright.close();
            } catch (Exception ignored) {
                // 忽略驱动进程退出异常
            }
            lease.playwright = null;
        }
    }

    /**
     * 轻量级探测 Playwright 驱动与配置的浏览器可执行文件是否存在
     */
    private boolean probePlaywrightBinary() {
        try (Playwright playwright = Playwright.create()) {
            BrowserType browserType = selectBrowserType(playwright);
            String executablePath = browserType.executablePath();
            if (executablePath == null || executablePath.isBlank()) {
                return false;
            }
            Path binaryPath = Paths.get(executablePath);
            return Files.exists(binaryPath) && Files.isExecutable(binaryPath);
        } catch (Throwable ex) {
            log.warn("Playwright 浏览器运行时自检未就绪: {}", sanitizeDiagnosticText(ex.getMessage()));
            return false;
        }
    }

    /**
     * 根据配置选择 Chromium 或 Firefox 引擎
     */
    private BrowserType selectBrowserType(Playwright playwright) {
        BrowserEngineTypeEnum engine = BrowserEngineTypeEnum.fromCode(workerProperties.getBrowserEngine());
        return engine == BrowserEngineTypeEnum.FIREFOX ? playwright.firefox() : playwright.chromium();
    }

    // ==================== DOM 选择、校验、PNG 解析与脱敏工具方法 ====================

    private void validatePreSubmitInputs(String title, String content, List<Path> imagePaths) {
        if (title == null || title.isBlank()) {
            throw new XhsJobExecutionException(XhsFailureStageEnum.PRE_SUBMIT, "小红书笔记标题不能为空");
        }
        if (title.trim().length() > XhsConstants.NOTE_TITLE_MAX_LENGTH) {
            throw new XhsJobExecutionException(
                    XhsFailureStageEnum.PRE_SUBMIT,
                    "小红书笔记标题长度不能超过 " + XhsConstants.NOTE_TITLE_MAX_LENGTH + " 个字符"
            );
        }
        if (content != null && content.length() > XhsConstants.NOTE_CONTENT_MAX_LENGTH) {
            throw new XhsJobExecutionException(
                    XhsFailureStageEnum.PRE_SUBMIT,
                    "小红书笔记正文长度不能超过 " + XhsConstants.NOTE_CONTENT_MAX_LENGTH + " 个字符"
            );
        }
        if (imagePaths == null || imagePaths.isEmpty()) {
            throw new XhsJobExecutionException(XhsFailureStageEnum.PRE_SUBMIT, "小红书图文发布至少需要 1 张图片");
        }
        if (imagePaths.size() > XhsConstants.NOTE_MAX_IMAGES) {
            throw new XhsJobExecutionException(
                    XhsFailureStageEnum.PRE_SUBMIT,
                    "小红书单篇图文最多支持 " + XhsConstants.NOTE_MAX_IMAGES + " 张图片"
            );
        }
        for (Path path : imagePaths) {
            if (path == null || !Files.isRegularFile(path)) {
                throw new XhsJobExecutionException(XhsFailureStageEnum.PRE_SUBMIT, "待上传的本地临时图片文件不存在");
            }
        }
    }

    private void inspectXiaohongshuNetworkResponse(Response response,
                                                   AtomicInteger uploadedNetworkCount,
                                                   AtomicInteger lastPublishHttpStatus,
                                                   AtomicBoolean securityHttp461Observed) {
        try {
            String url = Objects.toString(response.url(), "").toLowerCase(Locale.ROOT);
            String method = Objects.toString(response.request().method(), "").toUpperCase(Locale.ROOT);
            int status = response.status();

            if (status == XhsWorkerConstants.HTTP_STATUS_SECURITY_VERIFICATION) {
                securityHttp461Observed.set(true);
            }
            boolean isUploadMethod = "POST".equals(method) || "PUT".equals(method);
            boolean isCdnUpload = url.contains(XhsWorkerConstants.XHS_CDN_DOMAIN_SUFFIX)
                    && (url.contains("upload") || url.contains("/spectrum/"));
            boolean isXhsUpload = url.contains(XhsWorkerConstants.XHS_DOMAIN_SUFFIX)
                    && (url.contains("/upload") || url.contains("/image/") || url.contains("/media/"));
            if (isUploadMethod && (isCdnUpload || isXhsUpload) && status >= 200 && status < 300) {
                uploadedNetworkCount.incrementAndGet();
            }
            if ("POST".equals(method)
                    && url.contains(XhsWorkerConstants.XHS_DOMAIN_SUFFIX)
                    && (url.contains("/note") || url.contains("/publish"))) {
                lastPublishHttpStatus.set(status);
            }
        } catch (Exception ignored) {
            // 网络响应旁路采样绝不阻断主流程
        }
    }

    private boolean isCreatorLoginRedirect(Page page, String currentUrl) {
        if (isCreatorLoginUrl(currentUrl)) {
            return true;
        }
        for (Frame frame : page.frames()) {
            if (isCreatorLoginUrl(frame.url())) {
                return true;
            }
        }
        return false;
    }

    private boolean isCreatorLoginUrl(String url) {
        if (url == null || url.isBlank()) {
            return false;
        }
        try {
            URI uri = URI.create(url);
            String host = Objects.toString(uri.getHost(), "").toLowerCase(Locale.ROOT);
            String path = Objects.toString(uri.getPath(), "").toLowerCase(Locale.ROOT);
            return XhsWorkerConstants.CREATOR_HOST.equals(host)
                    && path.contains(XhsWorkerConstants.LOGIN_PATH_KEYWORD);
        } catch (Exception ex) {
            return url.toLowerCase(Locale.ROOT).contains("creator.xiaohongshu.com/login");
        }
    }

    private List<Frame> collectSearchFrames(Page page) {
        List<Frame> frames = new ArrayList<>();
        frames.add(page.mainFrame());
        for (Frame frame : page.frames()) {
            if (frame != page.mainFrame()) {
                frames.add(frame);
            }
        }
        return frames;
    }

    private Locator waitForFirstVisibleLocator(Page page, List<String> selectors, long timeoutMs) {
        long deadlineMs = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadlineMs) {
            Locator found = findFirstVisibleLocator(page, selectors);
            if (found != null) {
                return found;
            }
            page.waitForTimeout(XhsWorkerConstants.DOM_POLL_INTERVAL_MS);
        }
        return null;
    }

    private Locator findFirstVisibleLocator(Page page, List<String> selectors) {
        for (Frame frame : collectSearchFrames(page)) {
            for (String selector : selectors) {
                try {
                    Locator candidates = frame.locator(selector);
                    int count = candidates.count();
                    for (int i = 0; i < count; i++) {
                        Locator item = candidates.nth(i);
                        if (isLocatorVisible(item)) {
                            return item;
                        }
                    }
                } catch (Exception ignored) {
                    // 忽略单个选择器异常
                }
            }
        }
        return null;
    }

    private boolean isLocatorVisible(Locator locator) {
        try {
            return locator.isVisible();
        } catch (Exception ex) {
            return false;
        }
    }

    private void clickLocatorSafely(Locator locator) {
        try {
            locator.scrollIntoViewIfNeeded(new Locator.ScrollIntoViewIfNeededOptions().setTimeout(5_000D));
        } catch (Exception ignored) {
            // 忽略滚动微调失败
        }
        try {
            locator.click(new Locator.ClickOptions().setTimeout(5_000D));
            return;
        } catch (Exception firstEx) {
            try {
                locator.click(new Locator.ClickOptions().setTimeout(5_000D).setForce(true));
                return;
            } catch (Exception secondEx) {
                locator.evaluate("el => { el.scrollIntoView({block: 'center', inline: 'center'}); el.click(); }");
            }
        }
    }

    private String extractVisiblePageFeedback(Page page) {
        try {
            Locator alerts = page.locator(XhsWorkerConstants.PAGE_FEEDBACK_SELECTOR);
            int count = Math.min(alerts.count(), 10);
            for (int i = 0; i < count; i++) {
                Locator item = alerts.nth(i);
                if (isLocatorVisible(item)) {
                    String text = normalizeWhitespace(Objects.toString(item.innerText(), ""));
                    if (!text.isBlank()) {
                        return sanitizeDiagnosticText(text);
                    }
                }
            }
        } catch (Exception ignored) {
            // 忽略提取轻提示异常
        }
        return null;
    }

    private String safeBodyText(Page page) {
        try {
            return Objects.toString(page.textContent("body"), "");
        } catch (Exception ex) {
            return "";
        }
    }

    private boolean isSecurityVerificationVisible(Page page, String bodyText, boolean http461Observed) {
        String lowerBody = bodyText.toLowerCase(Locale.ROOT);
        boolean keywordInBody = containsAnyMarker(lowerBody, XhsWorkerConstants.VERIFICATION_TEXT_KEYWORDS);
        if (!http461Observed && !keywordInBody) {
            return false;
        }
        Locator marker = findFirstVisibleLocator(page, XhsWorkerConstants.VERIFICATION_TEXT_SELECTORS);
        if (marker != null) {
            return true;
        }
        Locator qrContainer = findFirstVisibleLocator(page, XhsWorkerConstants.QR_ELEMENT_SELECTORS);
        return http461Observed && qrContainer != null;
    }

    private boolean isPublishSucceeded(String currentUrl,
                                       String bodyText,
                                       String noteId,
                                       int lastPublishHttpStatus,
                                       boolean securityHttp461Observed) {
        if (securityHttp461Observed) {
            return false;
        }
        if (noteId != null && !noteId.isBlank()) {
            return true;
        }
        String lowerUrl = currentUrl.toLowerCase(Locale.ROOT);
        if (containsAnyMarker(lowerUrl, XhsWorkerConstants.PUBLISH_SUCCESS_URL_MARKERS)) {
            return true;
        }
        if (containsAnyMarker(bodyText, XhsWorkerConstants.PUBLISH_SUCCESS_TEXT_MARKERS)) {
            return true;
        }
        boolean leftPublishEditor = !lowerUrl.contains(XhsWorkerConstants.PUBLISH_PAGE_PATH)
                && lowerUrl.contains(XhsWorkerConstants.CREATOR_HOST)
                && !lowerUrl.contains(XhsWorkerConstants.LOGIN_PATH_KEYWORD);
        return leftPublishEditor && lastPublishHttpStatus >= 200 && lastPublishHttpStatus < 300;
    }

    private String extractNoteIdFromUrlOrDom(Page page, String currentUrl) {
        Matcher urlMatcher = NOTE_ID_PATTERN.matcher(Objects.toString(currentUrl, ""));
        if (urlMatcher.find()) {
            return urlMatcher.group(1);
        }
        try {
            Object hrefResult = page.evaluate("""
                    () => {
                      for (const a of document.querySelectorAll('a[href]')) {
                        const m = String(a.href || '').match(/(?:explore|discovery\\/item|note)\\/([a-fA-F0-9]{24})/);
                        if (m) return m[1];
                      }
                      return null;
                    }
                    """);
            return hrefResult instanceof String str && !str.isBlank() ? str : null;
        } catch (Exception ex) {
            return null;
        }
    }

    private String resolveValidatedPublishedUrl(String currentUrl, String noteId) {
        if (noteId != null && noteId.matches("^[a-fA-F0-9]{24}$")) {
            return XhsWorkerConstants.EXPLORE_NOTE_URL_PREFIX + noteId;
        }
        if (currentUrl != null && currentUrl.startsWith("https://")) {
            Matcher matcher = NOTE_ID_PATTERN.matcher(currentUrl);
            if (matcher.find()) {
                return XhsWorkerConstants.EXPLORE_NOTE_URL_PREFIX + matcher.group(1);
            }
        }
        return null;
    }

    private String buildValidatedCanonicalTweetUrl(String tweetId, String username) {
        if (tweetId == null || !X_TWEET_ID_PATTERN.matcher(tweetId).matches()
                || username == null || !X_USERNAME_PATTERN.matcher(username).matches()) {
            throw new XhsJobExecutionException(XhsFailureStageEnum.PRE_SUBMIT, "X 原帖作者用户名或状态 ID 格式不合法");
        }
        return String.format(XhsWorkerConstants.X_CANONICAL_URL_TEMPLATE, username, tweetId);
    }

    private boolean matchesCanonicalXTweetUrl(String url, String tweetId, String username) {
        if (url == null || url.isBlank()) {
            return false;
        }
        try {
            URI uri = URI.create(url);
            String scheme = Objects.toString(uri.getScheme(), "").toLowerCase(Locale.ROOT);
            String host = Objects.toString(uri.getHost(), "").toLowerCase(Locale.ROOT);
            int port = uri.getPort();
            if (!"https".equals(scheme)
                    || !XhsWorkerConstants.X_ALLOWED_HOSTS.contains(host)
                    || uri.getUserInfo() != null
                    || (port != -1 && port != 443)) {
                return false;
            }
            Matcher matcher = X_STATUS_PATH_PATTERN.matcher(Objects.toString(uri.getPath(), ""));
            return matcher.matches()
                    && matcher.group(1).equalsIgnoreCase(username)
                    && matcher.group(2).equals(tweetId);
        } catch (Exception ex) {
            return false;
        }
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> evaluateArticleCandidates(Page page) {
        Object raw = page.evaluate(X_ARTICLE_EXTRACT_JS);
        if (raw instanceof List<?> list) {
            List<Map<String, Object>> result = new ArrayList<>(list.size());
            for (Object item : list) {
                if (item instanceof Map<?, ?> map) {
                    result.add((Map<String, Object>) map);
                }
            }
            return result;
        }
        return List.of();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> evaluateArticleMediaState(Locator article) {
        Object raw = article.evaluate(X_ARTICLE_MEDIA_READY_JS);
        if (raw instanceof Map<?, ?> map) {
            return (Map<String, Object>) map;
        }
        return Map.of("mediaCount", 0, "ready", false, "fontsReady", false);
    }

    private Integer selectMatchedTweetArticleIndex(List<Map<String, Object>> candidates,
                                                   String tweetId,
                                                   String username) {
        List<Integer> matchedIndices = new ArrayList<>();
        for (Map<String, Object> candidate : candidates) {
            String articleUser = Objects.toString(candidate.get("username"), "");
            if (!articleUser.equalsIgnoreCase(username)) {
                continue;
            }
            Object urlsObj = candidate.get("timeUrls");
            if (urlsObj instanceof List<?> urls) {
                boolean timestampMatched = urls.stream()
                        .anyMatch(u -> matchesCanonicalXTweetUrl(Objects.toString(u, ""), tweetId, username));
                if (timestampMatched) {
                    matchedIndices.add(toInt(candidate.get("index")));
                }
            }
        }
        if (matchedIndices.size() > 1) {
            throw new XhsJobExecutionException(
                    XhsFailureStageEnum.PRE_SUBMIT,
                    "X 页面出现多个声称同一原帖身份的 article 节点，为防串帖已拒绝截图"
            );
        }
        return matchedIndices.size() == 1 ? matchedIndices.get(0) : null;
    }

    private void validateArticleBoundingBox(BoundingBox box) {
        if (box == null
                || box.width <= 0 || box.width > XhsWorkerConstants.X_MAX_CAPTURE_WIDTH
                || box.height <= 0 || box.height > XhsWorkerConstants.X_MAX_CAPTURE_HEIGHT) {
            throw new XhsJobExecutionException(
                    XhsFailureStageEnum.PRE_SUBMIT,
                    "X 原帖 article 可视尺寸异常或超出安全截图上限"
            );
        }
    }

    /**
     * 解析 PNG 二进制头部签名与 IHDR 块中的 32 位大端宽高像素值，并执行尺寸边界安全校验
     */
    private int[] parseAndValidatePngDimensions(byte[] pngBytes) {
        if (pngBytes == null
                || pngBytes.length < XhsWorkerConstants.X_MIN_PNG_BYTES
                || pngBytes.length > XhsWorkerConstants.X_MAX_PNG_BYTES) {
            throw new XhsJobExecutionException(XhsFailureStageEnum.PRE_SUBMIT, "X 原帖截图 PNG 字节大小超出安全范围");
        }
        for (int i = 0; i < PNG_SIGNATURE.length; i++) {
            if (pngBytes[i] != PNG_SIGNATURE[i]) {
                throw new XhsJobExecutionException(XhsFailureStageEnum.PRE_SUBMIT, "截图结果文件头不是合法的 PNG 格式");
            }
        }
        if (pngBytes[12] != 'I' || pngBytes[13] != 'H' || pngBytes[14] != 'D' || pngBytes[15] != 'R') {
            throw new XhsJobExecutionException(XhsFailureStageEnum.PRE_SUBMIT, "截图 PNG 缺少标准 IHDR 图像头块");
        }
        int width = ByteBuffer.wrap(pngBytes, 16, 4).getInt();
        int height = ByteBuffer.wrap(pngBytes, 20, 4).getInt();
        if (width < 1 || width > XhsWorkerConstants.X_MAX_CAPTURE_WIDTH
                || height < 1 || height > XhsWorkerConstants.X_MAX_CAPTURE_HEIGHT) {
            throw new XhsJobExecutionException(
                    XhsFailureStageEnum.PRE_SUBMIT,
                    "X 原帖截图 PNG 像素尺寸超出安全边界: " + width + "x" + height
            );
        }
        return new int[]{width, height};
    }

    /**
     * 规范化推文文本以便对比 API 推文正文（通常含 t.co 短链）与页面渲染正文（移除外链展示标签，保留提及、标点与语义词距）
     */
    private String normalizeXTweetText(String rawText) {
        if (rawText == null || rawText.isBlank()) {
            return "";
        }
        String unescaped = unescapeBasicHtmlEntities(rawText);
        String normalized = Normalizer.normalize(unescaped, Normalizer.Form.NFC);
        Matcher urlMatcher = HTTP_URL_PATTERN.matcher(normalized);
        StringBuilder sb = new StringBuilder();
        while (urlMatcher.find()) {
            String matched = urlMatcher.group();
            String trailingPunctuation = extractTrailingPunctuation(matched);
            urlMatcher.appendReplacement(sb, Matcher.quoteReplacement(trailingPunctuation));
        }
        urlMatcher.appendTail(sb);
        String withoutZeroWidth = ZERO_WIDTH_CHAR_PATTERN.matcher(sb.toString()).replaceAll("");
        return normalizeWhitespace(withoutZeroWidth);
    }

    private String unescapeBasicHtmlEntities(String input) {
        return input
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&nbsp;", " ");
    }

    private String extractTrailingPunctuation(String urlToken) {
        String punctuationSet = ".,!?;:)]}，。！？；：）】";
        int index = urlToken.length();
        while (index > 0 && punctuationSet.indexOf(urlToken.charAt(index - 1)) >= 0) {
            index--;
        }
        return urlToken.substring(index);
    }

    private String normalizeWhitespace(String value) {
        if (value == null) {
            return "";
        }
        String trimmed = value.replace('\u00A0', ' ').trim();
        return trimmed.isEmpty() ? "" : String.join(" ", trimmed.split("\\s+"));
    }

    private boolean containsAnyMarker(String text, List<String> markers) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        for (String marker : markers) {
            if (text.contains(marker)) {
                return true;
            }
        }
        return false;
    }

    private Integer readSeededCookieVersion(Path versionFile) {
        try {
            if (Files.isRegularFile(versionFile)) {
                return Integer.parseInt(Files.readString(versionFile, StandardCharsets.US_ASCII).trim());
            }
        } catch (Exception ignored) {
            // 版本标记损坏时重新注入即可
        }
        return null;
    }

    private String sha256HexBytes(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (Exception ex) {
            return cipherComponent.sha256Hex(Base64.getEncoder().encodeToString(bytes));
        }
    }

    private String sanitizeUrlForLog(String url) {
        if (url == null || url.isBlank()) {
            return "";
        }
        try {
            URI uri = URI.create(url);
            return new URI(uri.getScheme(), null, uri.getHost(), uri.getPort(), uri.getPath(), null, null).toString();
        } catch (Exception ex) {
            return "[url]";
        }
    }

    private String sanitizeDiagnosticText(String message) {
        if (message == null || message.isBlank()) {
            return "未知浏览器执行错误";
        }
        String redacted = SENSITIVE_LOG_PATTERN.matcher(message).replaceAll("$1$2***");
        if (redacted.length() > XhsWorkerConstants.MAX_ERROR_MESSAGE_LENGTH) {
            return redacted.substring(0, XhsWorkerConstants.MAX_ERROR_MESSAGE_LENGTH);
        }
        return redacted;
    }

    private double toDouble(Object value) {
        if (value instanceof Number num) {
            return num.doubleValue();
        }
        return 0D;
    }

    private int toInt(Object value) {
        if (value instanceof Number num) {
            return num.intValue();
        }
        return 0;
    }

    /**
     * 持久化浏览器会话租约内部结构（绑定专属单线程执行器保障 Playwright 线程安全）
     */
    private static final class BrowserLease {
        private final int adminId;
        private final Path profileDir;
        private final ExecutorService singleThreadExecutor;
        private int cookieVersion;
        private Playwright playwright;
        private BrowserContext context;
        private Page primaryPage;
        private boolean busy;
        private long lastUsedNano;

        private BrowserLease(int adminId, int cookieVersion, Path profileDir) {
            this.adminId = adminId;
            this.cookieVersion = cookieVersion;
            this.profileDir = profileDir;
            this.lastUsedNano = System.nanoTime();
            this.singleThreadExecutor = Executors.newSingleThreadExecutor(runnable -> {
                Thread thread = new Thread(
                        runnable,
                        XhsWorkerConstants.BROWSER_LEASE_THREAD_PREFIX + adminId
                );
                thread.setDaemon(true);
                return thread;
            });
        }
    }

    /**
     * 安全验证二维码内存缓存快照记录
     */
    private record CachedVerificationQr(String version, String dataUri, Instant capturedAt) {
    }

    /**
     * 池锁外异步回收被 LRU 淘汰的空闲浏览器实例工具
     */
    private static final class CompletableCleanup {
        private static void closeAsync(Consumer<BrowserLease> closer, BrowserLease lease) {
            Thread cleanupThread = new Thread(() -> closer.accept(lease), "xhs-browser-evict-" + lease.adminId);
            cleanupThread.setDaemon(true);
            cleanupThread.start();
        }
    }
}
