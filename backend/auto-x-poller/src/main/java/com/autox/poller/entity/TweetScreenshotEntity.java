package com.autox.poller.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.Instant;

/**
 * 推文原帖截图持久化实体（对应表：tweet_screenshots）
 */
@Data
@TableName("tweet_screenshots")
public class TweetScreenshotEntity {

    @TableId(value = "tweet_id", type = IdType.INPUT)
    private String tweetId;

    private String status;

    private Integer attempts;

    private Instant nextAttemptAt;

    private String leaseToken;

    private Instant leaseUntil;

    private String lastError;

    private String imagePath;

    private String sha256;

    private Integer width;

    private Integer height;

    private String canonicalUrl;

    private String authorUsername;

    private Instant capturedAt;

    private Instant createdAt;

    private Instant updatedAt;
}
