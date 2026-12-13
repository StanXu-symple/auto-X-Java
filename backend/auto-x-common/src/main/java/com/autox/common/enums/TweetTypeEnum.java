package com.autox.common.enums;

import lombok.Getter;

/**
 * 推文内容类型枚举
 */
@Getter
public enum TweetTypeEnum {

    ORIGINAL("original", "原创推文"),
    REPLY("reply", "回复"),
    RETWEET("retweet", "转推");

    private final String code;
    private final String description;

    TweetTypeEnum(String code, String description) {
        this.code = code;
        this.description = description;
    }

    public static TweetTypeEnum fromCode(String code) {
        for (TweetTypeEnum item : values()) {
            if (item.code.equalsIgnoreCase(code)) {
                return item;
            }
        }
        return ORIGINAL;
    }
}
