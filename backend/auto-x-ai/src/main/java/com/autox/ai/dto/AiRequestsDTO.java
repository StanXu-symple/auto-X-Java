package com.autox.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * AI 数据源、生成任务、文章发布对账、小红书操作、智能体对话及 Agent 流程请求 DTO 集合
 */
public final class AiRequestsDTO {

    private AiRequestsDTO() {
    }

    @Data
    public static class AiDataSourceSaveDTO {
        @NotBlank(message = "数据源名称不能为空")
        private String name;

        private String protocol = "openai_responses";

        @NotBlank(message = "Base URL 不能为空")
        private String baseUrl;

        @NotBlank(message = "默认模型名称不能为空")
        private String model;

        private String apiKey;
        private String reasoningEffort;
    }

    @Data
    public static class ModelDiscoveryDTO {
        @NotBlank(message = "Base URL 不能为空")
        private String baseUrl;
        private String apiKey;
    }

    @Data
    public static class ManualTweetGenerateDTO {
        private List<Integer> skillIds;
        private String featureCode;
        private String idempotencyKey;
    }

    @Data
    public static class DraftPatchDTO {
        private String title;
        private String content;
        private String excerpt;
        private Map<String, Object> metadata;
        private Integer revision;
    }

    @Data
    public static class PromptGenerationCreateDTO {
        @NotBlank(message = "请求标识不能为空")
        private String requestId;

        @NotBlank(message = "提示词生成需求描述不能为空")
        private String requirement;
    }

    @Data
    public static class ArticleCreateDTO {
        @NotBlank(message = "文章标题不能为空")
        private String title;

        @NotBlank(message = "文章正文不能为空")
        private String content;

        private String excerpt;
        private List<String> images;
    }

    @Data
    public static class ArticleUpdateDTO {
        private String title;
        private String content;
        private String excerpt;
        private List<String> images;
        private Boolean includeSourceScreenshot;
        private Integer revision;
    }

    @Data
    public static class ArticlePublishDTO {
        @NotBlank(message = "发布渠道不能为空")
        private String channel;

        private Integer botId;
        private List<String> groupOpenids;
    }

    @Data
    public static class PublishReconcileDTO {
        @NotBlank(message = "核对结论不能为空")
        private String decision;

        private String publishedUrl;
        private String note;
    }

    @Data
    public static class XhsLoginDTO {
        @NotBlank(message = "小红书 Cookie a1 不能为空")
        private String a1;

        @NotBlank(message = "小红书 Cookie web_session 不能为空")
        private String webSession;
    }

    @Data
    public static class XhsDirectPostDTO {
        @NotBlank(message = "笔记标题不能为空")
        private String title;

        @NotBlank(message = "笔记正文不能为空")
        private String content;

        private List<String> images;
    }

    @Data
    public static class AgentChatSendMessageDTO {
        @NotBlank(message = "消息请求 ID 不能为空")
        private String requestId;

        @NotBlank(message = "消息内容不能为空")
        private String content;

        private List<Integer> skillIds;
    }

    @Data
    public static class AgentNodeSaveDTO {
        @NotBlank(message = "节点名称不能为空")
        private String name;

        private String description;

        @NotBlank(message = "节点类型不能为空")
        private String nodeType;

        private List<Integer> skillIds;
        private Boolean isActive = Boolean.TRUE;
        private Integer version;
    }

    @Data
    public static class AgentWorkflowSaveDTO {
        @NotBlank(message = "流程名称不能为空")
        private String name;

        private String description;
        private List<Integer> nodeIds;
        private Boolean isActive = Boolean.TRUE;
        private Integer version;
    }

    @Data
    public static class AgentWorkflowRunCreateDTO {
        @NotNull(message = "流程 ID 不能为空")
        private Integer workflowId;

        private Integer workflowVersion;

        @NotBlank(message = "运行请求 ID 不能为空")
        private String requestId;

        @NotBlank(message = "任务输入要求不能为空")
        private String inputText;

        private Long articleId;
        private Integer articleRevision;
        private String tweetId;
    }
}
