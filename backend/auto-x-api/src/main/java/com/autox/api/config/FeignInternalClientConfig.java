package com.autox.api.config;

import com.autox.api.interceptor.InternalTokenFeignInterceptor;
import com.autox.common.config.AutoXSecurityProperties;
import feign.Request;
import feign.RequestInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;

import java.util.concurrent.TimeUnit;

/**
 * OpenFeign 客户端定制配置类
 * 配置长耗时浏览器发布任务的读取超时时间（310 秒）以及服务间认证拦截器
 */
public class FeignInternalClientConfig {

    private static final long CONNECT_TIMEOUT_SECONDS = 10L;
    private static final long READ_TIMEOUT_SECONDS = 310L;

    @Bean
    public RequestInterceptor internalTokenFeignInterceptor(
            AutoXSecurityProperties securityProperties,
            @Value("${spring.application.name:autox-service}") String applicationName) {
        return new InternalTokenFeignInterceptor(securityProperties, applicationName);
    }

    @Bean
    public Request.Options feignRequestOptions() {
        return new Request.Options(
                CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS,
                READ_TIMEOUT_SECONDS, TimeUnit.SECONDS,
                true
        );
    }
}
