package com.autox.poller.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * twscrape 浏览器 Cookie 凭据保存请求 DTO
 */
@Data
public class TwscrapeCredentialSaveDTO {

    @NotBlank(message = "账号标签不能为空")
    private String accountLabel;

    @NotBlank(message = "auth_token 不能为空")
    private String authToken;

    @NotBlank(message = "ct0 不能为空")
    private String ct0;

    private Boolean acknowledgedRisk;
}
