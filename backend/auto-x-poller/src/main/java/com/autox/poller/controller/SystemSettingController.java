package com.autox.poller.controller;

import com.autox.common.constant.ApiPathConstants;
import com.autox.poller.dto.SystemSettingsDTO;
import com.autox.poller.service.AppSettingService;
import com.autox.poller.vo.SystemSettingsVO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Auto-X 系统全局轮询参数控制器
 */
@RestController
@RequestMapping(ApiPathConstants.API_V1_PREFIX + "/settings")
public class SystemSettingController {

    private final AppSettingService appSettingService;

    public SystemSettingController(AppSettingService appSettingService) {
        this.appSettingService = appSettingService;
    }

    @GetMapping
    public SystemSettingsVO queryPollingSettings() {
        return appSettingService.getPollingSettings();
    }

    @PutMapping
    public SystemSettingsVO modifyPollingSettings(@Valid @RequestBody SystemSettingsDTO payload) {
        return appSettingService.updatePollingSettings(payload);
    }
}
