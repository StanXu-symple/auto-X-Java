package com.autox.common.enums;

import lombok.Getter;

/**
 * 文章发布渠道枚举
 */
@Getter
public enum PublishChannelEnum {

    QQ("qq", "腾讯 QQ 群"),
    XHS("xhs", "小红书");

    private final String code;
    private final String description;

    PublishChannelEnum(String code, String description) {
        this.code = code;
        this.description = description;
    }

    public static PublishChannelEnum fromCode(String code) {
        for (PublishChannelEnum item : values()) {
            if (item.code.equalsIgnoreCase(code)) {
                return item;
            }
        }
        throw new IllegalArgumentException("不支持的发布渠道: " + code);
    }
}
