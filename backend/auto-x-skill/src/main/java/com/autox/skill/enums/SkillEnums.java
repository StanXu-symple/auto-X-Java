package com.autox.skill.enums;

import lombok.Getter;

/**
 * Skill 与提示词来源及内容类型相关枚举集合
 */
public final class SkillEnums {

    private SkillEnums() {
    }

    @Getter
    public enum SkillSourceTypeEnum {
        CUSTOM("custom", "自定义创建"),
        GITHUB("github", "GitHub 仓库导入");

        private final String code;
        private final String description;

        SkillSourceTypeEnum(String code, String description) {
            this.code = code;
            this.description = description;
        }
    }

    @Getter
    public enum SkillContentTypeEnum {
        PROMPT("prompt", "提示词"),
        SKILL("skill", "结构化 Skill");

        private final String code;
        private final String description;

        SkillContentTypeEnum(String code, String description) {
            this.code = code;
            this.description = description;
        }
    }

    @Getter
    public enum ListenTaskStateEnum {
        ENABLED("enabled", "已启用"),
        PAUSED("paused", "已暂停"),
        ARCHIVED("archived", "已归档");

        private final String code;
        private final String description;

        ListenTaskStateEnum(String code, String description) {
            this.code = code;
            this.description = description;
        }
    }

    @Getter
    public enum QueueDecisionEnum {
        CONTINUE_OLD_SNAPSHOT("continue_old_snapshot", "继续按旧配置快照执行排队任务"),
        CANCEL_OLD_QUEUE("cancel_old_queue", "取消旧配置排队中的任务");

        private final String code;
        private final String description;

        QueueDecisionEnum(String code, String description) {
            this.code = code;
            this.description = description;
        }

        public static QueueDecisionEnum fromCode(String code) {
            for (QueueDecisionEnum item : values()) {
                if (item.code.equalsIgnoreCase(code)) {
                    return item;
                }
            }
            throw new IllegalArgumentException("不支持的队列决策类型: " + code);
        }
    }

    @Getter
    public enum BackfillStatusEnum {
        PENDING("pending", "待执行"),
        RUNNING("running", "扫描回填中"),
        COMPLETED("completed", "已完成"),
        FAILED("failed", "失败"),
        CANCELLED("cancelled", "已取消");

        private final String code;
        private final String description;

        BackfillStatusEnum(String code, String description) {
            this.code = code;
            this.description = description;
        }
    }
}
