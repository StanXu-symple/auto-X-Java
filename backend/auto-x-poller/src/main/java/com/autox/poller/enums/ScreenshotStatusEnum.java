package com.autox.poller.enums;

import lombok.Getter;

/**
 * 推文原帖截图采集状态枚举
 */
@Getter
public enum ScreenshotStatusEnum {

    PENDING("pending", "待截图"),
    RUNNING("running", "截图中"),
    SUCCEEDED("succeeded", "截图成功"),
    FAILED("failed", "截图失败");

    private final String code;
    private final String description;

    ScreenshotStatusEnum(String code, String description) {
        this.code = code;
        this.description = description;
    }
}
