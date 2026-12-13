package com.autox.common.components;

import com.autox.common.dto.AdminPrincipal;
import com.autox.common.enums.ErrorCodeEnum;
import com.autox.common.exception.BusinessException;
import org.springframework.stereotype.Component;

/**
 * 管理员请求线程上下文组件
 * 由鉴权拦截器在请求前置阶段写入，在 afterCompletion 阶段强制清理，防止线程池复用脏数据
 */
@Component
public class AdminContextComponent {

    private static final ThreadLocal<AdminPrincipal> HOLDER = new ThreadLocal<>();

    /**
     * 设置当前请求线程的管理员身份
     */
    public void setCurrentAdmin(AdminPrincipal principal) {
        HOLDER.set(principal);
    }

    /**
     * 获取当前请求线程的管理员身份（允许为空）
     */
    public AdminPrincipal getCurrentAdminOrNull() {
        return HOLDER.get();
    }

    /**
     * 获取当前已登录管理员身份，若未认证则抛出 401 业务异常
     */
    public AdminPrincipal getRequiredAdmin() {
        AdminPrincipal principal = HOLDER.get();
        if (principal == null || principal.getId() == null) {
            throw new BusinessException(ErrorCodeEnum.UNAUTHORIZED);
        }
        return principal;
    }

    /**
     * 清理当前线程绑定的身份上下文
     */
    public void clear() {
        HOLDER.remove();
    }
}
