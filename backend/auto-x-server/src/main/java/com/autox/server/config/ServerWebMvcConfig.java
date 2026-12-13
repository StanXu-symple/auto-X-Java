package com.autox.server.config;

import com.autox.auth.interceptor.AdminAuthInterceptor;
import com.autox.auth.interceptor.InternalServiceAuthInterceptor;
import com.autox.common.constant.ApiPathConstants;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 主服务全局 WebMvc 拦截器链路与跨域配置类
 */
@Configuration
public class ServerWebMvcConfig implements WebMvcConfigurer {

    private final AdminAuthInterceptor adminAuthInterceptor;
    private final InternalServiceAuthInterceptor internalServiceAuthInterceptor;

    public ServerWebMvcConfig(AdminAuthInterceptor adminAuthInterceptor,
                              InternalServiceAuthInterceptor internalServiceAuthInterceptor) {
        this.adminAuthInterceptor = adminAuthInterceptor;
        this.internalServiceAuthInterceptor = internalServiceAuthInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 内部微服务回调路由：校验共享服务令牌
        registry.addInterceptor(internalServiceAuthInterceptor)
                .addPathPatterns(ApiPathConstants.INTERNAL_API_V1_PREFIX + "/**");

        // 管理台业务路由：校验管理员 Bearer JWT 与 PostgreSQL 权威会话
        registry.addInterceptor(adminAuthInterceptor)
                .addPathPatterns(ApiPathConstants.API_V1_PREFIX + "/**")
                .excludePathPatterns(
                        ApiPathConstants.AUTH_LOGIN_PATH,
                        ApiPathConstants.API_V1_PREFIX + "/health/**",
                        ApiPathConstants.INTERNAL_API_V1_PREFIX + "/**"
                );
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOriginPatterns("*")
                .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .maxAge(3600);
    }
}
