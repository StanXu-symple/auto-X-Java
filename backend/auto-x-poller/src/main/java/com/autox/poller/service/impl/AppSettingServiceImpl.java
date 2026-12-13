package com.autox.poller.service.impl;

import com.autox.common.components.JsonComponent;
import com.autox.common.constant.SettingKeyConstants;
import com.autox.poller.dto.SystemSettingsDTO;
import com.autox.poller.entity.AppSettingEntity;
import com.autox.poller.enums.XProviderTypeEnum;
import com.autox.poller.mapper.AppSettingMapper;
import com.autox.poller.service.AppSettingService;
import com.autox.poller.vo.SystemSettingsVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;

/**
 * 全局系统配置服务实现类
 */
@Service
public class AppSettingServiceImpl implements AppSettingService {

    private final AppSettingMapper appSettingMapper;
    private final JsonComponent jsonComponent;

    public AppSettingServiceImpl(AppSettingMapper appSettingMapper,
                                 JsonComponent jsonComponent) {
        this.appSettingMapper = appSettingMapper;
        this.jsonComponent = jsonComponent;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void ensureDefaultSettingsSeeded() {
        Instant now = Instant.now();

        AppSettingEntity polling = new AppSettingEntity();
        polling.setKey(SettingKeyConstants.KEY_POLLING);
        polling.setValue(jsonComponent.toJson(Map.of(
                SettingKeyConstants.FIELD_GLOBAL_POLL_INTERVAL, SettingKeyConstants.DEFAULT_POLL_INTERVAL_SECONDS,
                SettingKeyConstants.FIELD_MAX_CONCURRENCY, SettingKeyConstants.DEFAULT_MAX_CONCURRENCY
        )));
        polling.setUpdatedAt(now);
        appSettingMapper.insertIfAbsent(polling);

        AppSettingEntity xSource = new AppSettingEntity();
        xSource.setKey(SettingKeyConstants.KEY_X_SOURCE);
        xSource.setValue(jsonComponent.toJson(Map.of(
                SettingKeyConstants.FIELD_PROVIDER, XProviderTypeEnum.OFFICIAL_API.getCode()
        )));
        xSource.setUpdatedAt(now);
        appSettingMapper.insertIfAbsent(xSource);
    }

    @Override
    public SystemSettingsVO getPollingSettings() {
        AppSettingEntity entity = appSettingMapper.selectById(SettingKeyConstants.KEY_POLLING);
        if (entity == null) {
            return SystemSettingsVO.builder()
                    .globalPollIntervalSeconds(SettingKeyConstants.DEFAULT_POLL_INTERVAL_SECONDS)
                    .maxConcurrency(SettingKeyConstants.DEFAULT_MAX_CONCURRENCY)
                    .build();
        }
        Map<String, Object> map = jsonComponent.toMapOrEmpty(entity.getValue());
        int interval = parseIntOrDefault(map.get(SettingKeyConstants.FIELD_GLOBAL_POLL_INTERVAL),
                SettingKeyConstants.DEFAULT_POLL_INTERVAL_SECONDS);
        int concurrency = parseIntOrDefault(map.get(SettingKeyConstants.FIELD_MAX_CONCURRENCY),
                SettingKeyConstants.DEFAULT_MAX_CONCURRENCY);
        return SystemSettingsVO.builder()
                .globalPollIntervalSeconds(interval)
                .maxConcurrency(concurrency)
                .updatedAt(entity.getUpdatedAt())
                .build();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SystemSettingsVO updatePollingSettings(SystemSettingsDTO request) {
        Instant now = Instant.now();
        AppSettingEntity entity = new AppSettingEntity();
        entity.setKey(SettingKeyConstants.KEY_POLLING);
        entity.setValue(jsonComponent.toJson(Map.of(
                SettingKeyConstants.FIELD_GLOBAL_POLL_INTERVAL, request.getGlobalPollIntervalSeconds(),
                SettingKeyConstants.FIELD_MAX_CONCURRENCY, request.getMaxConcurrency()
        )));
        entity.setUpdatedAt(now);
        appSettingMapper.upsertSetting(entity);
        return SystemSettingsVO.builder()
                .globalPollIntervalSeconds(request.getGlobalPollIntervalSeconds())
                .maxConcurrency(request.getMaxConcurrency())
                .updatedAt(now)
                .build();
    }

    @Override
    public XProviderTypeEnum getActiveXProvider() {
        AppSettingEntity entity = appSettingMapper.selectById(SettingKeyConstants.KEY_X_SOURCE);
        if (entity == null) {
            return XProviderTypeEnum.OFFICIAL_API;
        }
        Map<String, Object> map = jsonComponent.toMapOrEmpty(entity.getValue());
        Object providerObj = map.get(SettingKeyConstants.FIELD_PROVIDER);
        if (providerObj == null) {
            return XProviderTypeEnum.OFFICIAL_API;
        }
        try {
            return XProviderTypeEnum.fromCode(String.valueOf(providerObj));
        } catch (IllegalArgumentException ex) {
            return XProviderTypeEnum.OFFICIAL_API;
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void switchActiveXProvider(XProviderTypeEnum provider) {
        AppSettingEntity entity = new AppSettingEntity();
        entity.setKey(SettingKeyConstants.KEY_X_SOURCE);
        entity.setValue(jsonComponent.toJson(Map.of(
                SettingKeyConstants.FIELD_PROVIDER, provider.getCode()
        )));
        entity.setUpdatedAt(Instant.now());
        appSettingMapper.upsertSetting(entity);
    }

    private int parseIntOrDefault(Object raw, int defaultValue) {
        if (raw instanceof Number num) {
            return num.intValue();
        }
        if (raw != null) {
            try {
                return Integer.parseInt(String.valueOf(raw));
            } catch (NumberFormatException ignored) {
            }
        }
        return defaultValue;
    }
}
