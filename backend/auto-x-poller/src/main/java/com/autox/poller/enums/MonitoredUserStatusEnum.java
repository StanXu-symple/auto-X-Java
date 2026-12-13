package com.autox.poller.enums;

import lombok.Getter;

/**
 * 监听账号运行状态枚举
 */
@Getter
public enum MonitoredUserStatusEnum {

    IDLE("idle", "空闲待调度"),
    ACTIVE("active", "监听中"),
    POLLING("polling", "采集中"),
    PAUSED("paused", "已暂停"),
    ERROR("error", "采集异常"),
    RATE_LIMITED("rate_limited", "限流退避中"),
    ARCHIVED("archived", "已归档");

    private final String code;
    private final String description;

    MonitoredUserStatusEnum(String code, String description) {
        this.code = code;
        this.description = description;
    }
}
