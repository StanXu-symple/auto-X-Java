package com.autox.poller.enums;

import lombok.Getter;

/**
 * X 数据源提供方类型枚举
 */
@Getter
public enum XProviderTypeEnum {

    OFFICIAL_API("official_api", "官方 X API v2"),
    TWSCRAPE("twscrape", "实验性 twscrape Cookie 模式");

    private final String code;
    private final String description;

    XProviderTypeEnum(String code, String description) {
        this.code = code;
        this.description = description;
    }

    public static XProviderTypeEnum fromCode(String code) {
        for (XProviderTypeEnum item : values()) {
            if (item.code.equalsIgnoreCase(code)) {
                return item;
            }
        }
        throw new IllegalArgumentException("不支持的 X 数据源类型: " + code);
    }
}
