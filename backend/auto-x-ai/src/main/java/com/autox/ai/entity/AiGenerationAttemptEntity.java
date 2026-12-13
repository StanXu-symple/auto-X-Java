package com.autox.ai.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.Instant;

/**
 * AI 生成任务单次尝试执行记录实体（对应表：ai_generation_attempts）
 */
@Data
@TableName("ai_generation_attempts")
public class AiGenerationAttemptEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long jobId;

    private Integer lifetimeNumber;

    private Integer roundNumber;

    private Integer attemptNumber;

    private Instant startedAt;

    private Instant endedAt;

    private String status;

    private String errorType;

    private String errorSummary;

    private Integer durationMs;

    private String provider;

    private String modelName;

    private String dataSourceName;

    private Integer dataSourceVersion;
}
