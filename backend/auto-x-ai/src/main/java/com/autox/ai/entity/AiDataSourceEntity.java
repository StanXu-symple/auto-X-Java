package com.autox.ai.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.Instant;

/**
 * 统一 AI 数据源持久化实体（对应单例表：ai_data_sources）
 */
@Data
@TableName("ai_data_sources")
public class AiDataSourceEntity {

    @TableId(value = "id", type = IdType.INPUT)
    private Integer id;

    private String name;

    private String protocol;

    private String baseUrl;

    private String model;

    private String encryptedApiKey;

    private String keyHint;

    private String keyFingerprint;

    private String verificationStatus;

    private Integer version;

    private Instant lastVerifiedAt;

    private String lastError;

    private Instant createdAt;

    private Instant updatedAt;
}
