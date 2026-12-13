package com.autox.xhsworker.interceptor;

import com.autox.common.config.AutoXSecurityProperties;
import com.autox.common.constant.HeaderConstants;
import com.autox.common.enums.ErrorCodeEnum;
import com.autox.common.exception.BusinessException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * 服务间内部令牌校验拦截器
 * <p>
 * 对所有访问 {@code /v1/**} 与 {@code /api/**} 的请求校验 {@code X-Internal-Service-Token} 请求头。
 * 采用常量时间字节比对（{@link MessageDigest#isEqual(byte[], byte[])}）防御时序侧信道探测，
 * 严禁在日志中打印令牌明文。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class XhsInternalTokenInterceptor implements HandlerInterceptor {

    private final AutoXSecurityProperties securityProperties;

    @Override
    public boolean preHandle(HttpServletRequest request,
                             HttpServletResponse response,
                             Object handler) {
        String configuredToken = securityProperties.getInternalServiceToken();
        if (configuredToken == null || configuredToken.isBlank()) {
            log.error("执行器未配置有效的 autox.security.internal-service-token，拒绝内部请求");
            throw new BusinessException(ErrorCodeEnum.INTERNAL_ERROR, "执行器内部鉴权配置未就绪");
        }

        String presentedToken = request.getHeader(HeaderConstants.X_INTERNAL_SERVICE_TOKEN);
        if (presentedToken == null || presentedToken.isBlank()) {
            log.warn("拒绝缺少内部服务认证头的调用: method={}, uri={}, remoteAddr={}",
                    request.getMethod(), request.getRequestURI(), request.getRemoteAddr());
            throw new BusinessException(ErrorCodeEnum.UNAUTHORIZED, "缺少内部微服务认证令牌");
        }

        byte[] expectedBytes = configuredToken.getBytes(StandardCharsets.UTF_8);
        byte[] actualBytes = presentedToken.getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(expectedBytes, actualBytes)) {
            String caller = request.getHeader(HeaderConstants.X_INTERNAL_CALLER);
            log.warn("拒绝内部服务认证令牌不匹配的调用: method={}, uri={}, caller={}, remoteAddr={}",
                    request.getMethod(), request.getRequestURI(), caller, request.getRemoteAddr());
            throw new BusinessException(ErrorCodeEnum.UNAUTHORIZED, "内部微服务认证令牌校验失败");
        }
        return true;
    }
}
