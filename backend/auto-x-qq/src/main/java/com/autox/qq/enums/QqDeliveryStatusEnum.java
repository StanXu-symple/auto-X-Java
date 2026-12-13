package com.autox.qq.enums;

import lombok.Getter;

/**
 * QQ 消息投递状态枚举
 */
@Getter
public enum QqDeliveryStatusEnum {

    QUEUED("queued", "排队待发"),
    SENDING("sending", "发送中"),
    RETRY_WAIT("retry_wait", "等待重试"),
    SENT("sent", "已送达"),
    FAILED("failed", "发送失败"),
    CANCELLED("cancelled", "已取消");

    private final String code;
    private final String description;

    QqDeliveryStatusEnum(String code, String description) {
        this.code = code;
        this.description = description;
    }
}
