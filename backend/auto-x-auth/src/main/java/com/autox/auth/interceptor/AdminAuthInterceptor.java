package com.autox.auth.interceptor;

import com.autox.auth.service.AuthService;
import com.autox.common.components.AdminContextComponent;
import com.autox.common.constant.HeaderConstants;
import com.autox.common.dto.AdminPrincipal;
import com.autox.common.enums.ErrorCodeEnum;
import com.autox.common.exception.BusinessException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 管理台 API Bearer 会话鉴权拦截器
 * 拦截所有受保护的管理后台请求，验证 JWT 与 PostgreSQL 权威会话状态后注入线程上下文
 */
@Component
public class AdminAuthInterceptor implements HandlerInterceptor {

    private final AuthService authService;
    private final AdminContextComponent adminContextComponent;

    public AdminAuthInterceptor(AuthService authService,
                                AdminContextComponent adminContextComponent) {
        this.authService = authService;
        this.adminContextComponent = adminContextComponent;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (HttpMethod.OPTIONS.matches(request.getMethod())) {
            return true;
        }
        String authHeader = request.getHeader(HeaderConstants.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith(HeaderConstants.BEARER_PREFIX)) {
            throw new BusinessException(ErrorCodeEnum.UNAUTHORIZED);
        }
        String rawToken = authHeader.substring(HeaderConstants.BEARER_PREFIX.length()).trim();
        AdminPrincipal principal = authService.verifyBearerTokenAndSession(rawToken);
        adminContextComponent.setCurrentAdmin(principal);
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request,
                                HttpServletResponse response,
                                Object handler,
                                Exception ex) {
        adminContextComponent.clear();
    }
}
