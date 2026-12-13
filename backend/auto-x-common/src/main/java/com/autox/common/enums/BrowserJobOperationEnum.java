package com.autox.common.enums;

import lombok.Getter;

/**
 * 小红书与浏览器独立执行器操作类型枚举
 */
@Getter
public enum BrowserJobOperationEnum {

    LOGIN("login", "保存小红书登录态"),
    POST("post", "发布小红书图文笔记"),
    X_SCREENSHOT("x_screenshot", "采集 X 原帖截图");

    private final String code;
    private final String description;

    BrowserJobOperationEnum(String code, String description) {
        this.code = code;
        this.description = description;
    }

    public static BrowserJobOperationEnum fromCode(String code) {
        for (BrowserJobOperationEnum item : values()) {
            if (item.code.equalsIgnoreCase(code)) {
                return item;
            }
        }
        throw new IllegalArgumentException("不支持的浏览器任务操作: " + code);
    }
}
