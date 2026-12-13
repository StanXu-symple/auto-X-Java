package com.autox.poller.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * 轮询执行审计日志视图对象
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PollingRunVO {

    private Long id;

    private Integer monitoredUserId;

    private String username;

    private String trigger;

    private String status;

    private Instant startedAt;

    private Instant finishedAt;

    private Integer durationMs;

    private Integer tweetsFetched;

    private Integer tweetsInserted;

    private Integer httpStatus;

    private String errorMessage;

    private String workerId;

    private Instant rateLimitResetAt;
}
