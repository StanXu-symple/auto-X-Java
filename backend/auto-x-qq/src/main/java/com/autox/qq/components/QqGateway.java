package com.autox.qq.components;

import com.autox.qq.entity.QqBotAccountEntity;
import com.autox.qq.enums.QqOnlineStatus;

/** 机器人网关运行状态查询契约。 */
public interface QqGateway {
    /** 仅暴露状态及脱敏诊断，不暴露令牌或会话标识。 */
    record State(QqOnlineStatus status, String error) {}

    /** 查询当前凭据版本对应的连接状态。 */
    State state(QqBotAccountEntity bot);
}
