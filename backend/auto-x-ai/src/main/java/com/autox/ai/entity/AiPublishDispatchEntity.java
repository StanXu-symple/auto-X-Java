package com.autox.ai.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.Instant;

/**
 * AI 自动发布分发记录实体（对应表：ai_publish_dispatches）
 */
@Data
@TableName("ai_publish_dispatches")
public class AiPublishDispatchEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long jobId;

    private Long draftId;

    private Integer ownerAdminId;

    private String channel;

    private String status;

    private Integer attempts;

    private Integer rejectionAttempts;

    private Instant nextAttemptAt;

    /** 创建时由映射语句写入的不可变快照，状态回写不得将其作为字符串更新。 */
    @TableField(updateStrategy = FieldStrategy.NEVER)
    private String payloadSnapshot;

    private String articlePublishAttemptId;

    private String xhsJobId;

    private String lastError;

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
