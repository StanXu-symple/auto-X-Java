package com.autox.auth.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 管理员修改密码请求 DTO
 */
@Data
public class ChangePasswordRequestDTO {

    @NotBlank(message = "请输入当前密码")
    private String currentPassword;

    @NotBlank(message = "请输入新密码")
    private String newPassword;
}
