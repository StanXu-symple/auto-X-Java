package com.autox.poller.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * X 官方 API Bearer Token 保存请求 DTO
 */
@Data
public class XBearerTokenSaveDTO {

    @NotBlank(message = "Bearer Token 不能为空")
    private String bearerToken;

    private String acquisitionMethod;
}
