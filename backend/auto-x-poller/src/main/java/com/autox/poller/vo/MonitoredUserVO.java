package com.autox.poller.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * 监听账号详情响应 VO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MonitoredUserVO {

    private Integer id;

    private String username;

    private String xUserId;

    private String displayName;

    private String avatarUrl;

    private Boolean isActive;

    private Integer pollIntervalSeconds;

    private Integer effectivePollIntervalSeconds;

    private Boolean includeReplies;

    private Boolean includeRetweets;

    private Boolean screenshotEnabled;

    private Integer initialSyncDays;

    private Instant archivedAt;

    private Instant lastPolledAt;

    private Instant nextPollAt;

    private String lastTweetId;

    private String status;

    private String lastError;

    private Integer consecutiveFailures;

    private Long tweetCount;

    private Instant createdAt;

    private Instant updatedAt;
}
