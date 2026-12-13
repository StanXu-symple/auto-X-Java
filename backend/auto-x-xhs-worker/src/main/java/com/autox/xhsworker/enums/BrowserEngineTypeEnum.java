package com.autox.xhsworker.enums;

import lombok.Getter;

/**
 * Playwright 底层持久化浏览器引擎类型枚举
 */
@Getter
public enum BrowserEngineTypeEnum {

    /**
     * Chromium 内核浏览器引擎（默认推荐，对小红书创作者中心及现代富文本兼容性最佳）
     */
    CHROMIUM("chromium", "Chromium 浏览器引擎"),

    /**
     * Firefox 内核浏览器引擎（兼容原 Camoufox 用户配置行为）
     */
    FIREFOX("firefox", "Firefox 浏览器引擎");

    /**
     * 引擎配置编码
     */
    private final String code;

    /**
     * 引擎中文说明
     */
    private final String description;

    BrowserEngineTypeEnum(String code, String description) {
        this.code = code;
        this.description = description;
    }

    /**
     * 根据配置编码解析浏览器引擎类型，默认回退至 CHROMIUM
     *
     * @param code 配置字符串
     * @return 浏览器引擎枚举
     */
    public static BrowserEngineTypeEnum fromCode(String code) {
        if (code == null || code.isBlank()) {
            return CHROMIUM;
        }
        for (BrowserEngineTypeEnum item : values()) {
            if (item.code.equalsIgnoreCase(code.trim())) {
                return item;
            }
        }
        return CHROMIUM;
    }
}
