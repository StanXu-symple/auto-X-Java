package com.autox.poller.enums;

import lombok.Getter;

/**
 * 单次轮询执行记录状态枚举
 */
@Getter
public enum PollRunStatusEnum {

    RUNNING("running", "运行中"),
    SUCCESS("success", "成功"),
    PARTIAL("partial", "部分成功（待续传）"),
    FAILED("failed", "失败"),
    SKIPPED("skipped", "已跳过");

    private final String code;
    private final String description;

    PollRunStatusEnum(String code, String description) {
        this.code = code;
        this.description = description;
    }
}
