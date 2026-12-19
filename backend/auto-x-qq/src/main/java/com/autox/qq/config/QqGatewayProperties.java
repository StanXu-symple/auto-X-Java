package com.autox.qq.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** 可单独关闭长连接以使用纯回调模式，并遵循渠道总调度开关。 */
@Data
@Component
@ConfigurationProperties(prefix = "autox.qq")
public class QqGatewayProperties {
    private boolean schedulerEnabled = true;
    private boolean gatewayEnabled = true;
}
