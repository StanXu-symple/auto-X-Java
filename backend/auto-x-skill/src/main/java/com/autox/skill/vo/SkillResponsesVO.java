package com.autox.skill.vo;

import com.autox.common.vo.PaginatedVO;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * AI 创作设置、提示词/Skills 及监听任务响应视图对象集合
 */
public final class SkillResponsesVO {

    private SkillResponsesVO() {
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AiSettingsVO {
        private Boolean enabled;
        private Boolean autoGenerate;
        private String provider;
        private String model;
        private String baseUrl;
        private String bridgeUrl;
        private boolean providerReady;
        private boolean keyConfigured;
        private String keyStatus;
        private String workerStatus;
        private Instant workerLastHeartbeat;
        private String promptTemplate;
        private String language;
        private String tone;
        private String reasoningEffort;
        private Integer maxAttempts;
        private Integer maxOutputTokens;
        private Integer requestTimeoutSeconds;
        private Instant updatedAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AiSkillVO {
        private Integer id;
        private String name;
        private String description;
        private String instructions;
        private Object outputSchema;
        private Boolean isActive;
        private Integer version;
        private String sourceType;
        private String contentType;
        private Map<String, Object> sourceMetadata;
        private Instant createdAt;
        private Instant updatedAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class GithubSkillImportResultVO {
        private String repository;
        private String commit;
        private int created;
        private int updated;
        private int unchanged;
        private List<AiSkillVO> skills;
        private List<String> warnings;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ListenTaskStatsVO {
        private long matched;
        private long queued;
        private long running;
        private long retryWait;
        private long succeeded;
        private long failed;
        private long cancelled;
        private long lifetimeAttempts;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StatusReasonsVO {
        private String status;
        private List<String> reasons;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ListenTaskAccountItemVO {
        private Integer id;
        private String username;
        private String displayName;
        private Boolean isActive;
        private String status;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ListenTaskVO {
        private Long id;
        private Integer ownerAdminId;
        private String name;
        private String desiredState;
        private String queueHoldReason;
        private Boolean allMonitoredUsers;
        private List<Integer> monitoredUserIds;
        private List<ListenTaskAccountItemVO> accounts;
        private String listenMode;
        private List<Integer> skillIds;
        private List<AiSkillVO> skills;
        private List<String> autoPublishChannels;
        private Boolean screenshotEnabled;
        private Integer qqBotId;
        private List<String> qqGroupOpenids;
        private String featureCode;
        private Integer configVersion;
        private Integer initialSyncDays;
        private Integer maxAttemptsOverride;
        private String languageOverride;
        private String toneOverride;
        private Integer maxOutputTokensOverride;
        private StatusReasonsVO health;
        private StatusReasonsVO dependency;
        private ListenTaskStatsVO stats;
        private String dataSourceName;
        private String dataSourceModel;
        private Boolean dataSourceReady;
        private Instant activatedAt;
        private Instant effectiveFrom;
        private Instant archivedAt;
        private Instant createdAt;
        private Instant updatedAt;
    }

    @Data
    @EqualsAndHashCode(callSuper = true)
    public static class ListenTaskPageVO extends PaginatedVO<ListenTaskVO> {
        private ListenTaskStatsVO summary;

        public static ListenTaskPageVO of(PaginatedVO<ListenTaskVO> page, ListenTaskStatsVO summary) {
            ListenTaskPageVO vo = new ListenTaskPageVO();
            vo.setItems(page.getItems());
            vo.setTotal(page.getTotal());
            vo.setPage(page.getPage());
            vo.setPageSize(page.getPageSize());
            vo.setPages(page.getPages());
            vo.setSummary(summary);
            return vo;
        }
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ListenTaskPreviewResultVO {
        private long matched;
        private long duplicates;
        private long legacyGenerated;
        private long pending;
        private List<Map<String, Object>> unavailableAccounts;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class BackfillVO {
        private Long id;
        private Long taskId;
        private String requestId;
        private Instant fromAt;
        private Instant toAt;
        private String status;
        private Integer scannedCount;
        private Integer enqueuedCount;
        private String lastError;
        private Instant createdAt;
        private Instant updatedAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ListenTaskEventVO {
        private Long id;
        private String eventType;
        private String summary;
        private Long jobId;
        private Long backfillId;
        private Instant createdAt;
    }
}
