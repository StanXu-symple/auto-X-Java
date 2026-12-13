package com.autox.common.enums;

import lombok.Getter;

/**
 * 浏览器任务持久化状态枚举
 */
@Getter
public enum BrowserJobStateEnum {

    RUNNING("running", "执行中"),
    SUCCEEDED("succeeded", "执行成功"),
    FAILED("failed", "明确失败"),
    UNCERTAIN("uncertain", "结果待核对");

    private final String code;
    private final String description;

    BrowserJobStateEnum(String code, String description) {
        this.code = code;
        this.description = description;
    }

    public boolean isTerminal() {
        return this == SUCCEEDED || this == FAILED || this == UNCERTAIN;
    }

    public static BrowserJobStateEnum fromCode(String code) {
        for (BrowserJobStateEnum item : values()) {
            if (item.code.equalsIgnoreCase(code)) {
                return item;
            }
        }
        return UNCERTAIN;
    }
}
