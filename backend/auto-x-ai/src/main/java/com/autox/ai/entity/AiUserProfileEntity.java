package com.autox.ai.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.Instant;

/**
 * 监听账号作者长期画像实体（对应表：ai_user_profiles）
 */
@Data
@TableName("ai_user_profiles")
public class AiUserProfileEntity {

    @TableId(value = "monitored_user_id", type = IdType.INPUT)
    private Integer monitoredUserId;

    private String identitySummary;

    private String focusSummary;

    private String relationshipSummary;

    private String recurringTopics;

    private String evidence;

    private Double confidence;

    private Integer version;

    private Long lastSourceTweetId;

    private Instant createdAt;

    private Instant updatedAt;
}
