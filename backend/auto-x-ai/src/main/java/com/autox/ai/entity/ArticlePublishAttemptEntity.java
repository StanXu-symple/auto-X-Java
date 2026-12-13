package com.autox.ai.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.Instant;

/**
 * 文章发布历史尝试记录实体（对应表：article_publish_attempts）
 */
@Data
@TableName("article_publish_attempts")
public class ArticlePublishAttemptEntity {

    @TableId(value = "attempt_id", type = IdType.INPUT)
    private String attemptId;

    private Long articleId;

    private String channel;

    private String status;

    private String targetSummary;

    private Integer deliveryCount;

    private String error;

    private String reconciliationResult;

    private String reconciliationNote;

    private String publishedUrl;

    private Instant reconciledAt;

    private Integer reconciledByAdminId;

    private Instant startedAt;

    private Instant completedAt;

    private Instant createdAt;

    private Instant updatedAt;
}
