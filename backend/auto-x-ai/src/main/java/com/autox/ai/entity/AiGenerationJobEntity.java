package com.autox.ai.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.Instant;

/**
 * AI 草稿生成任务实体（对应表：ai_generation_jobs）
 */
@Data
@TableName("ai_generation_jobs")
public class AiGenerationJobEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long sourceTweetId;

    private Long listenTaskId;

    private String triggerType;

    private String taskSnapshot;

    private Integer taskConfigVersion;

    private Integer lifetimeAttempts;

    private Boolean isArchived;

    private String featureCode;

    private Integer skillId;

    private String skillIds;

    private String skillSnapshot;

    private String idempotencyKey;

    private String status;

    private String provider;

    private String model;

    private Integer attempts;

    private Integer maxAttempts;

    private Instant nextAttemptAt;

    private Instant leaseExpiresAt;

    private String claimToken;

    private String claimedBy;

    private Boolean manual;

    private String lastError;

    private String requestSnapshot;

    private String responseSnapshot;

    private String promptHash;

    private String sourceTextHash;

    private Instant startedAt;

    private Instant completedAt;

    private Instant publishOutboxInitializedAt;

    private Instant createdAt;

    private Instant updatedAt;
}
