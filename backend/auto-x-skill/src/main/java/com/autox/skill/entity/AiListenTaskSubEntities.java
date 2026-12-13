package com.autox.skill.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.Instant;

/**
 * AI 监听任务与监听账号、有序 Skills、历史回填及生命周期事件的关联实体定义
 */
public final class AiListenTaskSubEntities {

    private AiListenTaskSubEntities() {
    }

    @Data
    @TableName("ai_listen_task_subscriptions")
    public static class SubscriptionEntity {
        @TableId(type = IdType.AUTO)
        private Long id;
        private Long taskId;
        private Integer monitoredUserId;
        private Instant effectiveFrom;
        private Instant createdAt;
    }

    @Data
    @TableName("ai_listen_task_skills")
    public static class TaskSkillEntity {
        @TableId(type = IdType.AUTO)
        private Long id;
        private Long taskId;
        private Integer skillId;
        private Integer priority;
    }

    @Data
    @TableName("ai_listen_task_backfills")
    public static class BackfillEntity {
        @TableId(type = IdType.AUTO)
        private Long id;
        private Long taskId;
        private String requestId;
        private Instant fromAt;
        private Instant toAt;
        private String configSnapshot;
        private String status;
        private Instant cursorPostedAt;
        private Long cursorTweetId;
        private Integer scannedCount;
        private Integer enqueuedCount;
        private String lastError;
        private Instant createdAt;
        private Instant updatedAt;
    }

    @Data
    @TableName("ai_listen_task_events")
    public static class EventEntity {
        @TableId(type = IdType.AUTO)
        private Long id;
        private Long taskId;
        private String eventType;
        private Long jobId;
        private Long backfillId;
        private String summary;
        private String details;
        private Instant createdAt;
    }
}
