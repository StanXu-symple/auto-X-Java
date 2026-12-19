package com.autox.poller.dto;

import lombok.Data;

/**
 * 更新监听账号配置请求 DTO
 */
@Data
public class MonitoredUserUpdateDTO {

    private Integer pollIntervalSeconds;

    private Boolean includeReplies;

    private Boolean includeRetweets;

    private Boolean screenshotEnabled;
}
