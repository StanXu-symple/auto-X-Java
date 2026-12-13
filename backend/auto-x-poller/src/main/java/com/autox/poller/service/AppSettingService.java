package com.autox.poller.service;

import com.autox.poller.dto.SystemSettingsDTO;
import com.autox.poller.enums.XProviderTypeEnum;
import com.autox.poller.vo.SystemSettingsVO;

/**
 * 全局系统配置服务接口（面向接口编程）
 */
public interface AppSettingService {

    /**
     * 启动时幂等初始化默认轮询设置与默认 X 数据源设置
     */
    void ensureDefaultSettingsSeeded();

    /**
     * 获取当前全局轮询设置
     */
    SystemSettingsVO getPollingSettings();

    /**
     * 更新全局轮询设置（修改后下一轮调度即时生效，无需重启）
     */
    SystemSettingsVO updatePollingSettings(SystemSettingsDTO request);

    /**
     * 获取当前激活的 X 数据源枚举类型
     */
    XProviderTypeEnum getActiveXProvider();

    /**
     * 切换激活的 X 数据源
     */
    void switchActiveXProvider(XProviderTypeEnum provider);
}
