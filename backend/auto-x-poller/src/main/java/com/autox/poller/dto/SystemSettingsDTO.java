package com.autox.poller.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 系统轮询设置更新请求 DTO
 */
@Data
public class SystemSettingsDTO {

    @NotNull(message = "默认轮询周期不能为空")
    @Min(value = 15, message = "默认轮询周期不能小于 15 秒")
    @Max(value = 86400, message = "默认轮询周期不能超过 86400 秒")
    private Integer globalPollIntervalSeconds;

    @NotNull(message = "最大并发数不能为空")
    @Min(value = 1, message = "最大并发数不能小于 1")
    @Max(value = 100, message = "最大并发数不能超过 100")
    private Integer maxConcurrency;
}
