package com.autox.poller.components;

import com.autox.poller.entity.MonitoredUserEntity;
import com.autox.poller.enums.PollTriggerEnum;
import com.autox.poller.mapper.MonitoredUserMapper;
import com.autox.poller.service.AppSettingService;
import com.autox.poller.service.MonitoredUserService;
import com.autox.poller.service.TweetService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.Executor;

import static com.autox.poller.config.PollerExecutorConfig.POLLER_TASK_EXECUTOR_BEAN;

/**
 * 动态轮询与原帖截图定时调度组件
 * 每隔固定周期扫描 PostgreSQL 中已到期的活跃账号与待截图记录，使用 FOR UPDATE SKIP LOCKED 保证并发安全
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "autox.poller", name = "scheduler-enabled", havingValue = "true", matchIfMissing = true)
public class PollingSchedulerComponent {

    private final MonitoredUserMapper monitoredUserMapper;
    private final MonitoredUserService monitoredUserService;
    private final AppSettingService appSettingService;
    private final TweetService tweetService;
    private final Executor pollerExecutor;

    public PollingSchedulerComponent(MonitoredUserMapper monitoredUserMapper,
                                     MonitoredUserService monitoredUserService,
                                     AppSettingService appSettingService,
                                     TweetService tweetService,
                                     @Qualifier(POLLER_TASK_EXECUTOR_BEAN) Executor pollerExecutor) {
        this.monitoredUserMapper = monitoredUserMapper;
        this.monitoredUserService = monitoredUserService;
        this.appSettingService = appSettingService;
        this.tweetService = tweetService;
        this.pollerExecutor = pollerExecutor;
    }

    /**
     * 每 3 秒扫描一次到期的监听账号并分发到轮询线程池
     */
    @Scheduled(fixedDelayString = "${autox.poller.scan-delay-ms:3000}", initialDelay = 5000)
    public void scheduleDueAccounts() {
        try {
            int maxConcurrency = Math.max(1, appSettingService.getPollingSettings().getMaxConcurrency());
            Instant now = Instant.now();
            // 抢占时先设置 180 秒临时租约时间，防止同一账号被重复扫描投递
            List<MonitoredUserEntity> dueAccounts = monitoredUserMapper.claimDueUsersForPolling(
                    now, now.plusSeconds(180), maxConcurrency
            );
            for (MonitoredUserEntity account : dueAccounts) {
                pollerExecutor.execute(() -> monitoredUserService.executePollForAccount(account, PollTriggerEnum.SCHEDULED));
            }
        } catch (Exception ex) {
            log.error("定时扫描到期监听账号异常", ex);
        }
    }

    /**
     * 每 5 秒消费一次待执行的原帖截图任务
     */
    @Scheduled(fixedDelayString = "${autox.poller.screenshot-delay-ms:5000}", initialDelay = 10000)
    public void scheduleTweetScreenshots() {
        try {
            tweetService.processNextDueScreenshot();
        } catch (Exception ex) {
            log.debug("定时消费原帖截图任务异常: {}", ex.getMessage());
        }
    }
}
