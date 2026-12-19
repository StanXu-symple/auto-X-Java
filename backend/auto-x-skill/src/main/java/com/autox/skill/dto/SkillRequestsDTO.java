package com.autox.skill.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.util.List;

/**
 * AI 创作设置、提示词/Skills 及 AI 监听任务请求 DTO 集合
 */
public final class SkillRequestsDTO {

    private SkillRequestsDTO() {
    }

    @Data
    public static class AiSettingUpdateDTO {
        private Boolean enabled;
        private Boolean autoGenerate;
        private String promptTemplate;
        private String language;
        private String tone;
        private String reasoningEffort;
        private Integer maxAttempts;
        private Integer maxOutputTokens;
        private Integer requestTimeoutSeconds;
    }

    @Data
    public static class SkillCreateDTO {
        private String contentType;

        @NotBlank(message = "提示词名称不能为空")
        private String name;

        private String description;

        @NotBlank(message = "指令内容不能为空")
        private String instructions;

        private Boolean isActive = Boolean.TRUE;
    }

    @Data
    public static class SkillUpdateDTO {
        private String name;
        private String description;
        private String instructions;
        private Boolean isActive;
    }

    @Data
    public static class GithubSkillImportDTO {
        @NotBlank(message = "GitHub 仓库地址不能为空")
        private String url;

        private String ref;

        private String path;
    }

    @Data
    public static class ListenTaskSaveDTO {
        @NotBlank(message = "监听任务名称不能为空")
        private String name;

        private String desiredState;
        private Boolean allMonitoredUsers;
        private List<Integer> monitoredUserIds;
        private String listenMode;
        private List<Integer> skillIds;
        private List<String> autoPublishChannels;
        private Boolean screenshotEnabled;
        private Integer qqBotId;
        private List<String> qqGroupOpenids;
        private Integer initialSyncDays;
        private Integer maxAttemptsOverride;
        private String languageOverride;
        private String toneOverride;
        private Integer maxOutputTokensOverride;
        private Integer configVersion;
    }

    @Data
    public static class ListenTaskPreviewDTO {
        private Long taskId;
        private String name;
        private Boolean allMonitoredUsers;
        private List<Integer> monitoredUserIds;
        private String listenMode;
        private List<Integer> skillIds;
        private Integer initialSyncDays;
        private String fromAt;
        private String toAt;
        private Boolean excludeLegacyGenerated;
    }

    @Data
    public static class QueueDecisionRequestDTO {
        @NotBlank(message = "队列决策不能为空")
        private String decision;
    }

    @Data
    public static class BackfillCreateDTO {
        @NotBlank(message = "历史回填起始时间不能为空")
        private String fromAt;

        @NotBlank(message = "历史回填截止时间不能为空")
        private String toAt;

        private String requestId;
        private Boolean excludeLegacyGenerated;
    }
}
