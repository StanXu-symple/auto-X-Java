package com.autox.common.constant;

/**
 * 认证与安全相关常量类
 */
public final class AuthConstants {

    private AuthConstants() {
    }

    /**
     * 默认管理员用户名
     */
    public static final String DEFAULT_ADMIN_USERNAME = "admin";

    /**
     * 默认管理员角色标识
     */
    public static final String DEFAULT_ADMIN_ROLE = "admin";

    /**
     * 返回给前端的令牌类型名称
     */
    public static final String TOKEN_TYPE_BEARER = "bearer";

    /**
     * 管理员新密码最小长度（与前端安全校验一致）
     */
    public static final int MIN_PASSWORD_LENGTH = 12;

    /**
     * 默认会话有效期（秒）：24 小时
     */
    public static final long DEFAULT_SESSION_TTL_SECONDS = 86400L;

    /**
     * JWT Claim：会话 ID
     */
    public static final String CLAIM_SESSION_ID = "sid";

    /**
     * JWT Claim：管理员用户名
     */
    public static final String CLAIM_USERNAME = "username";

    /**
     * JWT Claim：令牌角色
     */
    public static final String CLAIM_ROLE = "role";

    /**
     * 审计主体类型：管理员
     */
    public static final String ACTOR_TYPE_ADMIN = "admin";

    /**
     * 审计主体类型：内部服务
     */
    public static final String ACTOR_TYPE_SERVICE = "service";

    /**
     * 审计事件：登录成功
     */
    public static final String EVENT_LOGIN_SUCCESS = "admin_login_succeeded";

    /**
     * 审计事件：登录失败
     */
    public static final String EVENT_LOGIN_FAILED = "admin_login_failed";

    /**
     * 审计事件：修改密码
     */
    public static final String EVENT_PASSWORD_CHANGED = "admin_password_changed";

    /**
     * 审计事件：主动退出登录
     */
    public static final String EVENT_LOGOUT = "admin_logout";

    /**
     * 会话吊销原因：用户主动登出
     */
    public static final String REVOKE_REASON_LOGOUT = "user_logout";

    /**
     * 会话吊销原因：密码更新全量失效
     */
    public static final String REVOKE_REASON_PASSWORD_CHANGE = "password_changed";
}
