package com.autox.auth.service;

import com.autox.auth.dto.ChangePasswordRequestDTO;
import com.autox.auth.dto.LoginRequestDTO;
import com.autox.auth.vo.AuthUserVO;
import com.autox.auth.vo.LoginResponseVO;
import com.autox.common.dto.AdminPrincipal;

/**
 * 管理员认证与会话管理服务接口（面向接口编程）
 */
public interface AuthService {

    /**
     * 首次启动时幂等初始化默认管理员账号（若已存在则不覆盖既有密码）
     */
    void ensureDefaultAdminSeeded();

    /**
     * 管理员用户名密码登录，创建 PostgreSQL 持久化会话并签发令牌
     */
    LoginResponseVO login(LoginRequestDTO request, String remoteAddress);

    /**
     * 获取当前已认证管理员信息
     */
    AuthUserVO getCurrentUser(AdminPrincipal principal);

    /**
     * 修改当前管理员密码，并立即吊销该管理员名下全部活跃会话
     */
    void changePassword(AdminPrincipal principal, ChangePasswordRequestDTO request, String remoteAddress);

    /**
     * 主动退出登录，吊销当前会话与令牌 JTI
     */
    void logout(AdminPrincipal principal, String remoteAddress);

    /**
     * 校验 Bearer 令牌签名及 PostgreSQL 中的会话存活、未吊销及管理员启用状态
     */
    AdminPrincipal verifyBearerTokenAndSession(String bearerToken);
}
