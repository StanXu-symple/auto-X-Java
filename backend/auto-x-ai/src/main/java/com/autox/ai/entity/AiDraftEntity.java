package com.autox.ai.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.Instant;

/**
 * 文章草稿与正式文章统一持久化实体（对应表：ai_drafts）
 * 同时支撑 AI 生成草稿编辑与文章管理（/api/v1/articles）的多渠道发布
 */
@Data
@TableName("ai_drafts")
public class AiDraftEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long jobId;

    private Long sourceTweetId;

    private String articleSource;

    private String title;

    private String content;

    private String excerpt;

    private String images;

    private String publishStatus;

    private String publishChannel;

    private String publishAttemptId;

    private String publishError;

    private Instant publishedAt;

    private String metadata;

    private Integer revision;

    private Instant createdAt;

    private Instant updatedAt;
}
