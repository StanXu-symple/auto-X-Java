package com.autox.auth.interceptor;

import com.autox.common.config.AutoXSecurityProperties;
import com.autox.common.constant.HeaderConstants;
import com.autox.common.enums.ErrorCodeEnum;
import com.autox.common.exception.BusinessException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * 服务间内部接口鉴权拦截器（用于校验 OpenFeign 回调请求头中的共享令牌）
 * 采用常量时间字节比对（MessageDigest.isEqual）防止时序侧信道攻击
 */
@Component
public class InternalServiceAuthInterceptor implements HandlerInterceptor {

    private final AutoXSecurityProperties securityProperties;

    public InternalServiceAuthInterceptor(AutoXSecurityProperties securityProperties) {
        this.securityProperties = securityProperties;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String provided = request.getHeader(HeaderConstants.X_INTERNAL_SERVICE_TOKEN);
        String expected = securityProperties.getInternalServiceToken();
        if (provided == null || expected == null || expected.isBlank()) {
            throw new BusinessException(ErrorCodeEnum.UNAUTHORIZED, "内部服务调用凭证缺失");
        }
        boolean matched = MessageDigest.isEqual(
                provided.getBytes(StandardCharsets.UTF_8),
                expected.getBytes(StandardCharsets.UTF_8)
        );
        if (!matched) {
            throw new BusinessException(ErrorCodeEnum.FORBIDDEN, "内部服务调用凭证校验失败");
        }
        return true;
    }
}
