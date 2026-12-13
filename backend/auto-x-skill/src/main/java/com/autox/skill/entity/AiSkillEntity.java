package com.autox.skill.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.Instant;

/**
 * AI 提示词与导入 Skill 持久化实体（对应表：ai_skills）
 */
@Data
@TableName("ai_skills")
public class AiSkillEntity {

    @TableId(type = IdType.AUTO)
    private Integer id;

    private String name;

    private String description;

    private String instructions;

    private String outputSchema;

    private Boolean isActive;

    private Integer version;

    private String remoteSkillId;

    private String remoteSkillVersion;

    private String sourceType;

    private String contentType;

    private String sourceKey;

    private String sourceMetadata;

    private Instant createdAt;

    private Instant updatedAt;
}
