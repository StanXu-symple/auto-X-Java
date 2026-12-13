package com.autox.auth.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 当前登录管理员视图对象
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuthUserVO {

    private Integer id;

    private String username;

    private String displayName;

    private String role;

    private Boolean isActive;
}
