package com.autox.ai.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.Instant;

/**
 * AI 提示词自动生成记录实体（对应表：prompt_generations）
 */
@Data
@TableName("prompt_generations")
public class PromptGenerationEntity {

    @TableId(value = "id", type = IdType.INPUT)
    private String id;

    private Integer adminId;

    private String requestId;

    private String requirement;

    private String configSnapshot;

    private String status;

    private String result;

    private String error;

    private String claimToken;

    private Instant leaseExpiresAt;

    private Instant createdAt;

    private Instant updatedAt;
}
