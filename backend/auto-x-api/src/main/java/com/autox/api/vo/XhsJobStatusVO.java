package com.autox.api.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * 小红书与浏览器任务执行状态及结果视图对象
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class XhsJobStatusVO {

    private String jobId;

    private String namespace;

    /**
     * 状态编码：running / succeeded / failed / uncertain
     */
    private String state;

    /**
     * 当 state=failed 时，标识是否为点击发布前的明确失败（可安全重试，不会导致重复发帖）
     */
    private Boolean failureConfirmed;

    private String message;

    private String publishedUrl;

    private String noteId;

    private String error;

    private ScreenshotResultMeta screenshotMeta;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ScreenshotResultMeta {
        private boolean screenshotReady;
        private long sizeBytes;
        private String sha256;
        private Integer width;
        private Integer height;
        private String canonicalUrl;
        private String authorUsername;
        private Instant capturedAt;
    }
}
