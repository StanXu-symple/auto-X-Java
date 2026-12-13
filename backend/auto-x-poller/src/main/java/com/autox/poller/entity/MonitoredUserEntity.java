package com.autox.poller.entity;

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

    private Integer initialSyncDays;

    private Integer pollIntervalSeconds;

    private String status;

    private String lastTweetId;

    private String paginationToken;

    private String paginationSinceId;

    private String paginationNewestId;

    private String manualPollToken;

    private Long pollGeneration;

    private Instant lastPolledAt;

    private Instant nextPollAt;

    private String lastError;

    private Integer consecutiveFailures;

    private Instant archivedAt;

    private Instant createdAt;

    private Instant updatedAt;
}
