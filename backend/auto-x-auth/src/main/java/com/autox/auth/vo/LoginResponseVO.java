package com.autox.auth.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 登录成功令牌与用户信息响应对象
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LoginResponseVO {

    private String accessToken;

    private String tokenType;

    private Long expiresIn;

    private AuthUserVO user;
}
