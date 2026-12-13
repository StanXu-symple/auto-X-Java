package com.autox.qq.enums;

import lombok.Getter;

/**
 * QQ 消息投递记录业务种类枚举
 */
@Getter
public enum QqDeliveryKindEnum {

    TWEET("tweet", "采集推文自动推送"),
    TEST("test", "群目标测试消息"),
    BATCH("batch", "内容流批量推送"),
    SCHEDULED("scheduled", "定时任务自动发送"),
    SCHEDULED_MANUAL("scheduled_manual", "定时任务手动立即发送"),
    ARTICLE("article", "文章发布推送");

    private final String code;
    private final String description;

    QqDeliveryKindEnum(String code, String description) {
        this.code = code;
        this.description = description;
    }
}
