package com.autox.api.interceptor;

import com.autox.common.config.AutoXSecurityProperties;
import com.autox.common.constant.HeaderConstants;
import feign.RequestInterceptor;
import feign.RequestTemplate;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;

/**
 * OpenFeign 服务间内部认证与链路追踪请求拦截器
 * 自动为每次服务间 Feign 请求注入共享内部认证令牌与当前链路 TraceId
 */
public class InternalTokenFeignInterceptor implements RequestInterceptor {

    private final AutoXSecurityProperties securityProperties;
    private final String applicationName;

    public InternalTokenFeignInterceptor(AutoXSecurityProperties securityProperties,
                                         @Value("${spring.application.name:autox-service}") String applicationName) {
        this.securityProperties = securityProperties;
        this.applicationName = applicationName;
    }

    @Override
    public void apply(RequestTemplate template) {
        template.header(HeaderConstants.X_INTERNAL_SERVICE_TOKEN, securityProperties.getInternalServiceToken());
        template.header(HeaderConstants.X_INTERNAL_CALLER, applicationName);
        String traceId = MDC.get(HeaderConstants.MDC_TRACE_ID_KEY);
        if (traceId != null && !traceId.isBlank()) {
            template.header(HeaderConstants.X_REQUEST_ID, traceId);
        }
    }
}
