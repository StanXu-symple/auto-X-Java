package com.autox.poller.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * 系统轮询设置响应 VO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SystemSettingsVO {

    private Integer globalPollIntervalSeconds;

    private Integer maxConcurrency;

    private Instant updatedAt;
}
