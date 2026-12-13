package com.autox.qq.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.Instant;

/**
 * QQ 消息投递 Outbox 实体（对应表：qq_deliveries）
 */
@Data
@TableName("qq_deliveries")
public class QqDeliveryEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Integer taskId;

    private Integer targetId;

    private Long sourceTweetId;

    private Long articleId;

    private String articlePublishAttemptId;

    private Integer sequence;

    private String mediaPath;

    private String kind;

    private String idempotencyKey;

    private String botName;

    private String botAppId;

    private Integer botVersion;

    private String targetName;

    private String groupOpenid;

    private String messageBody;

    private String status;

    private Integer attempts;

    private Integer maxAttempts;

    private Instant nextAttemptAt;

    private Instant leaseExpiresAt;

    private String claimToken;

    private String claimedBy;

    private String providerMessageId;

    private String lastError;

    private Instant startedAt;

    private Instant completedAt;

    private Instant createdAt;

    private Instant updatedAt;
}
