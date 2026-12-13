package com.autox.ai.enums;

import lombok.Getter;

/**
 * AI 生成任务、文章发布、对账决策、智能体对话及 Agent 节点流程状态枚举集合
 */
public final class AiEnums {

    private AiEnums() {
    }

    @Getter
    public enum AiJobStatusEnum {
        QUEUED("queued", "排队中"),
        RUNNING("running", "生成中"),
        RETRY_WAIT("retry_wait", "等待重试"),
        SUCCEEDED("succeeded", "已完成"),
        FAILED("failed", "失败"),
        CANCELLED("cancelled", "已取消");

        private final String code;
        private final String description;

        AiJobStatusEnum(String code, String description) {
            this.code = code;
            this.description = description;
        }
    }

    @Getter
    public enum AiTriggerTypeEnum {
        MANUAL("manual", "手动触发"),
        LISTEN_TASK("listen_task", "监听任务触发"),
        LEGACY_AUTO("legacy_auto", "历史自动触发");

        private final String code;
        private final String description;

        AiTriggerTypeEnum(String code, String description) {
            this.code = code;
            this.description = description;
        }
    }

    @Getter
    public enum ArticleSourceEnum {
        AI("ai", "AI 创作"),
        USER("user", "人工创建");

        private final String code;
        private final String description;

        ArticleSourceEnum(String code, String description) {
            this.code = code;
            this.description = description;
        }
    }

    @Getter
    public enum ArticlePublishStatusEnum {
        UNPUBLISHED("unpublished", "未发布"),
        QUEUED("queued", "推送中"),
        PUBLISHED("published", "已发布"),
        FAILED("failed", "发布失败"),
        UNCERTAIN("uncertain", "结果待核对");

        private final String code;
        private final String description;

        ArticlePublishStatusEnum(String code, String description) {
            this.code = code;
            this.description = description;
        }
    }

    @Getter
    public enum DispatchStatusEnum {
        PENDING("pending", "待投递"),
        RETRY_WAIT("retry_wait", "等待重试"),
        DISPATCHING("dispatching", "投递中"),
        RECONCILING("reconciling", "自动确认结果中"),
        ACCEPTED("accepted", "已受理"),
        PUBLISHED("published", "已推送"),
        FAILED("failed", "推送失败"),
        UNCERTAIN("uncertain", "结果待核对");

        private final String code;
        private final String description;

        DispatchStatusEnum(String code, String description) {
            this.code = code;
            this.description = description;
        }
    }

    @Getter
    public enum ReconciliationDecisionEnum {
        PUBLISHED("published", "确认为已发布"),
        NOT_PUBLISHED("not_published", "确认为未发布（允许重试）"),
        UNCERTAIN("uncertain", "维持待核对保护");

        private final String code;
        private final String description;

        ReconciliationDecisionEnum(String code, String description) {
            this.code = code;
            this.description = description;
        }

        public static ReconciliationDecisionEnum fromCode(String code) {
            for (ReconciliationDecisionEnum item : values()) {
                if (item.code.equalsIgnoreCase(code)) {
                    return item;
                }
            }
            throw new IllegalArgumentException("不支持的对账决策: " + code);
        }
    }

    @Getter
    public enum AgentNodeTypeEnum {
        CUSTOM("custom", "文本处理节点"),
        ARTICLE("article", "文章生成/修订节点"),
        REVIEW("review", "文章审核/评分节点");

        private final String code;
        private final String description;

        AgentNodeTypeEnum(String code, String description) {
            this.code = code;
            this.description = description;
        }

        public static AgentNodeTypeEnum fromCode(String code) {
            for (AgentNodeTypeEnum item : values()) {
                if (item.code.equalsIgnoreCase(code)) {
                    return item;
                }
            }
            throw new IllegalArgumentException("不支持的 Agent 节点类型: " + code);
        }
    }
}
