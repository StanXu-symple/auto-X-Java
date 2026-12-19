package com.autox.ai.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * AI 数据源、生成任务、文章与发布对账响应视图对象集合
 */
public final class AiResponsesVO {

    private AiResponsesVO() {
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AiDataSourceStatusVO {
        private boolean configured;
        private String name;
        private String protocol;
        private String baseUrl;
        private String model;
        private String reasoningEffort;
        private String keyHint;
        private String verificationStatus;
        private Instant lastVerifiedAt;
        private String lastError;
        private Integer version;
        private boolean cacheActive;
        private int cacheTtlSeconds;
        private Instant updatedAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AiDataSourceTestVO {
        private boolean valid;
        private String verificationStatus;
        private String message;
        private List<String> models;
        private Instant checkedAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AutoPublishDispatchVO {
        private Long id;
        private Long jobId;
        private Long draftId;
        private String channel;
        private String status;
        private Integer attempts;
        private Integer rejectionAttempts;
        private Instant nextAttemptAt;
        private String xhsJobId;
        private String lastError;
        private String reconciliationResult;
        private String reconciliationNote;
        private String publishedUrl;
        private Instant reconciledAt;
        private Integer reconciledByAdminId;
        private Instant startedAt;
        private Instant completedAt;
        private Instant createdAt;
        private Instant updatedAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AiDraftVO {
        private Long id;
        private Long jobId;
        private Long sourceTweetId;
        private String title;
        private String content;
        private String excerpt;
        private Map<String, Object> metadata;
        private Integer revision;
        private Instant createdAt;
        private Instant updatedAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AiJobVO {
        private Long id;
        private Long sourceTweetId;
        private String sourceTweetPlatformId;
        private String sourceUsername;
        private String sourceText;
        private Long listenTaskId;
        private String listenTaskName;
        private String triggerType;
        private String featureCode;
        private List<Integer> skillIds;
        private String status;
        private String provider;
        private String model;
        private Integer attempts;
        private Integer maxAttempts;
        private Integer lifetimeAttempts;
        private Boolean manual;
        private String lastError;
        private AiDraftVO draft;
        private List<AutoPublishDispatchVO> autoPublishDispatches;
        private Instant nextAttemptAt;
        private Instant startedAt;
        private Instant completedAt;
        private Instant createdAt;
        private Instant updatedAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AiGenerationAttemptVO {
        private Long id;
        private Long jobId;
        private Integer lifetimeNumber;
        private Integer roundNumber;
        private Integer attemptNumber;
        private String status;
        private Instant startedAt;
        private Instant endedAt;
        private Integer durationMs;
        private String errorType;
        private String errorSummary;
        private String provider;
        private String modelName;
        private String dataSourceName;
        private Integer dataSourceVersion;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PromptGenerationVO {
        private String id;
        private String status;
        private Map<String, Object> result;
        private String error;
        private Instant createdAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SourceScreenshotBriefVO {
        private String tweetId;
        private Instant capturedAt;
        private String sha256;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ArticleVO {
        private Long id;
        private Long jobId;
        private String sourceTweetId;
        private String sourceUrl;
        private SourceScreenshotBriefVO sourceScreenshot;
        private Boolean includeSourceScreenshot;
        private String articleSource;
        private String title;
        private String content;
        private String excerpt;
        private List<String> images;
        private String publishStatus;
        private List<AutoPublishDispatchVO> autoPublishDispatches;
        private String publishChannel;
        private String publishError;
        private Instant publishedAt;
        private Integer revision;
        private Instant createdAt;
        private Instant updatedAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ArticlePublishHistoryVO {
        private String attemptId;
        private String channel;
        private String status;
        private String targetSummary;
        private Integer deliveryCount;
        private String error;
        private String reconciliationResult;
        private String reconciliationNote;
        private String publishedUrl;
        private Instant reconciledAt;
        private Integer reconciledByAdminId;
        private Instant startedAt;
        private Instant completedAt;
        private Instant createdAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ArticlePublishResultVO {
        private String message;
        private String channel;
        private String publishStatus;
        private List<Long> deliveryIds;
    }
}
