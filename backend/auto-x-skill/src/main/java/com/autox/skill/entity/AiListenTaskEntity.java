package com.autox.skill.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.Instant;

/**
 * AI 监听任务主实体（对应表：ai_listen_tasks）
 */
@Data
@TableName("ai_listen_tasks")
public class AiListenTaskEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Integer ownerAdminId;

    private String name;

    private String desiredState;

    private String queueHoldReason;

    private Boolean allMonitoredUsers;

    private String listenMode;

    private String autoPublishChannels;

    private Boolean screenshotEnabled;
    private Integer qqBotId;

    private String qqGroupOpenids;

    private String featureCode;

    private Integer configVersion;

    private Instant activatedAt;

    private Instant effectiveFrom;

    private Integer initialSyncDays;

    private Instant initialBackfillFrom;

    private Instant initialBackfillTo;

    private Instant archivedAt;

    private Integer maxAttemptsOverride;

    private String languageOverride;

    private String toneOverride;

    private Integer maxOutputTokensOverride;

    private Instant createdAt;

    private Instant updatedAt;
}
