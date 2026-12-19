package com.autox.poller.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.Instant;

/**
 * X 监听账号实体（对应表：monitored_users）
 */
@Data
@TableName("monitored_users")
public class MonitoredUserEntity {

    @TableId(type = IdType.AUTO)
    private Integer id;

    private String username;

    private String xUserId;

    private String displayName;

    private String avatarUrl;

    private Boolean isActive;

    private Boolean includeReplies;

    private Boolean includeRetweets;

    private Boolean screenshotEnabled;

    private Integer initialSyncDays;

    private Integer pollIntervalSeconds;

    private String status;

    private String lastTweetId;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String paginationToken;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String paginationSinceId;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String paginationNewestId;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String manualPollToken;

    private Long pollGeneration;

    private Instant lastPolledAt;

    private Instant nextPollAt;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String lastError;

    private Integer consecutiveFailures;

    private Instant archivedAt;

    private Instant createdAt;

    private Instant updatedAt;
}
