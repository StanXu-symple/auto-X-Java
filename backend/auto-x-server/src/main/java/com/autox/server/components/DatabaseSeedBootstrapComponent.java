package com.autox.server.components;

import com.autox.auth.service.AuthService;
import com.autox.poller.service.AppSettingService;
import com.autox.qq.service.QqChannelService;
import com.autox.skill.service.AiSkillService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 服务启动数据库默认种子数据幂等初始化组件
 * 依次确保默认管理员账号、全局轮询设置、QQ 默认占位符以及内置提示词与 AI 设置初始化就绪
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "autox.bootstrap", name = "seed-enabled", havingValue = "true", matchIfMissing = true)
public class DatabaseSeedBootstrapComponent implements ApplicationRunner {

    private final AuthService authService;
    private final AppSettingService appSettingService;
    private final QqChannelService qqChannelService;
    private final AiSkillService aiSkillService;

    public DatabaseSeedBootstrapComponent(AuthService authService,
                                          AppSettingService appSettingService,
                                          QqChannelService qqChannelService,
                                          AiSkillService aiSkillService) {
        this.authService = authService;
        this.appSettingService = appSettingService;
        this.qqChannelService = qqChannelService;
        this.aiSkillService = aiSkillService;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            authService.ensureDefaultAdminSeeded();
            appSettingService.ensureDefaultSettingsSeeded();
            qqChannelService.ensureDefaultPlaceholdersSeeded();
            aiSkillService.ensureDefaultSkillsAndSettingsSeeded();
            log.info("Auto-X 主后端服务基础种子数据幂等校验完毕");
        } catch (Exception ex) {
            log.error("启动阶段检查数据库种子数据出现异常，请确认 PostgreSQL 已初始化 sql/schema.sql", ex);
        }
    }
}
