package com.autox.qq.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 机器人网关运行状态，与凭据校验结果相互独立。 */
@Getter
@RequiredArgsConstructor
public enum QqOnlineStatus {
    ONLINE("online", "在线"), CONNECTING("connecting", "连接中"),
    OFFLINE("offline", "离线"), DISABLED("disabled", "已停用");

    private final String code;
    private final String description;

    /** 将管理接口状态码转换为运行状态。 */
    public static QqOnlineStatus fromCode(String code) {
        for (QqOnlineStatus value : values()) {
            if (value.code.equals(code)) return value;
        }
        throw new IllegalArgumentException("未知的机器人在线状态");
    }
}
