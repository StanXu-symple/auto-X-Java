package com.autox.poller.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 新增监听账号请求 DTO
 */
@Data
public class MonitoredUserCreateDTO {

    @NotBlank(message = "X 用户名不能为空")
    private String username;

    private Integer initialSyncDays = 7;

    private Integer pollIntervalSeconds;

    private Boolean includeReplies = Boolean.TRUE;

    private Boolean includeRetweets = Boolean.TRUE;

    private Boolean screenshotEnabled = Boolean.FALSE;
}
