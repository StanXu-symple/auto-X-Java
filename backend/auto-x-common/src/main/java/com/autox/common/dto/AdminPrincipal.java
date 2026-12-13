package com.autox.common.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 当前已认证管理员身份信息对象
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminPrincipal {

    /**
     * 管理员主键 ID
     */
    private Integer id;

    /**
     * 管理员登录账号
     */
    private String username;

    /**
     * 当前认证会话 ID
     */
    private String sessionId;

    /**
     * 当前 JWT 唯一标识 JTI
     */
    private String tokenJti;
}
