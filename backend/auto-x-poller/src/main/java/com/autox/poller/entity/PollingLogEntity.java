package com.autox.poller.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.Instant;

/**
 * 轮询执行记录审计实体（对应表：polling_logs）
 */
@Data
@TableName("polling_logs")
public class PollingLogEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Integer monitoredUserId;

    private String trigger;

    private String status;

    private String workerId;

    private Instant startedAt;

    private Instant finishedAt;

    private Integer durationMs;

    private Integer tweetsFetched;

    private Integer tweetsInserted;

    private Integer httpStatus;

    private String errorMessage;

    private Instant rateLimitResetAt;
}
