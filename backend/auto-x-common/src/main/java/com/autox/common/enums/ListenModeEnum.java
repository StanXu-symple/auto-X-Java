package com.autox.common.enums;

import lombok.Getter;

/**
 * 监听内容过滤模式枚举（用于 AI 监听任务与 QQ 群通知目标）
 */
@Getter
public enum ListenModeEnum {

    ALL("all", "全部内容"),
    ORIGINAL("original", "仅原创"),
    REPLY("reply", "仅回复"),
    RETWEET("retweet", "仅转推");

    private final String code;
    private final String description;

    ListenModeEnum(String code, String description) {
        this.code = code;
        this.description = description;
    }

    /**
     * 判断给定推文类型是否匹配当前监听模式
     *
     * @param tweetTypeCode 推文类型编码
     * @return 是否命中过滤条件
     */
    public boolean matches(String tweetTypeCode) {
        if (this == ALL) {
            return true;
        }
        return this.code.equalsIgnoreCase(tweetTypeCode);
    }

    public static ListenModeEnum fromCode(String code) {
        if (code == null || code.isBlank()) {
            return ALL;
        }
        for (ListenModeEnum item : values()) {
            if (item.code.equalsIgnoreCase(code)) {
                return item;
            }
        }
        return ALL;
    }
}
