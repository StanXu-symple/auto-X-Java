package com.autox.poller.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * X 数据源激活类型切换请求 DTO
 */
@Data
public class XSourceProviderSwitchDTO {

    @NotBlank(message = "数据源类型不能为空")
    private String provider;
}
