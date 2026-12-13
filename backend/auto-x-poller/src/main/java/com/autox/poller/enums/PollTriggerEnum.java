package com.autox.poller.enums;

import lombok.Getter;

/**
 * 轮询触发来源枚举
 */
@Getter
public enum PollTriggerEnum {

    SCHEDULED("scheduled", "定时调度"),
    MANUAL("manual", "手动立即轮询");

    private final String code;
    private final String description;

    PollTriggerEnum(String code, String description) {
        this.code = code;
        this.description = description;
    }
}
