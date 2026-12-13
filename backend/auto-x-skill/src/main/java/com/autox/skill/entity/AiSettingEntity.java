package com.autox.skill.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.Instant;

/**
 * AI 创作全局设置实体（对应单例表：ai_settings）
 */
@Data
@TableName("ai_settings")
public class AiSettingEntity {

    @TableId(value = "id", type = IdType.INPUT)
    private Integer id;

    private Boolean enabled;

    private Boolean autoGenerate;

    private String provider;

    private String model;

    private String baseUrl;

    private String bridgeUrl;

    private String promptTemplate;

    private String language;

    private String tone;

    private String reasoningEffort;

    private Integer maxAttempts;

    private Integer maxOutputTokens;

    private Integer requestTimeoutSeconds;

    private Instant updatedAt;
}
