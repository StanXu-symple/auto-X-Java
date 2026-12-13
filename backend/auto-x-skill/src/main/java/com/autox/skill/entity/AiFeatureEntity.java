package com.autox.skill.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.Instant;

/**
 * AI 功能点定义实体（对应表：ai_features）
 */
@Data
@TableName("ai_features")
public class AiFeatureEntity {

    @TableId(type = IdType.AUTO)
    private Integer id;

    private String code;

    private String name;

    private String description;

    private String basePrompt;

    private Boolean isActive;

    private Instant createdAt;

    private Instant updatedAt;
}
