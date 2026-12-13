package com.autox.auth.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 管理员登录请求 DTO
 */
@Data
public class LoginRequestDTO {

    @NotBlank(message = "请输入管理员用户名")
    private String username;

    @NotBlank(message = "请输入登录密码")
    private String password;
}
