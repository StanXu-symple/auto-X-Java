package com.autox.xhsworker.config;

import com.autox.common.constant.XhsConstants;
import com.autox.xhsworker.enums.BrowserEngineTypeEnum;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 小红书与浏览器独立执行器配置属性绑定类
 */
@Data
@ConfigurationProperties(prefix = "autox.xhs")
public class XhsWorkerProperties {

    /**
     * 持久化浏览器会话池最大保留实例数（默认 1，适配 2GB 容器内存上限）
     */
    private int browserPoolSize = 1;

    /**
     * 同时允许执行的浏览器任务最大并发数（默认 1，串行保障稳定性）
     */
    private int maxConcurrency = 1;

    /**
     * 是否启用无头模式运行浏览器（生产环境默认 true）
     */
    private boolean headless = true;

    /**
     * Playwright 浏览器引擎类型（chromium 或 firefox）
     */
    private String browserEngine = BrowserEngineTypeEnum.CHROMIUM.getCode();

    /**
     * 单次浏览器任务最大执行超时时间（秒，默认 300 秒）
     */
    private int jobTimeoutSeconds = XhsConstants.DEFAULT_JOB_TIMEOUT_SECONDS;

    /**
     * 管理员持久化浏览器用户资料根目录
     */
    private String profileRootDir = "./data/xhs-profiles";

    /**
     * 临时解码上传图片、安全验证二维码与原帖截图产物根目录
     */
    private String artifactTempDir = "./data/xhs-artifacts";

    /**
     * 获取规范化后的浏览器池大小（最小为 1）
     *
     * @return 规范化池容量
     */
    public int normalizedBrowserPoolSize() {
        return Math.max(1, browserPoolSize);
    }

    /**
     * 获取规范化后的最大任务并发度（最小为 1）
     *
     * @return 规范化并发度
     */
    public int normalizedMaxConcurrency() {
        return Math.max(1, maxConcurrency);
    }

    /**
     * 获取规范化后的任务超时秒数（最小为 30 秒）
     *
     * @return 规范化超时秒数
     */
    public int normalizedJobTimeoutSeconds() {
        return Math.max(30, jobTimeoutSeconds);
    }
}
