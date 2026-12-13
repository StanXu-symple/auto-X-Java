package com.autox.qq.components;

import com.autox.qq.service.QqChannelService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * QQ 定时任务与投递队列周期性调度执行组件
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "autox.qq", name = "scheduler-enabled", havingValue = "true", matchIfMissing = true)
public class QqDeliverySchedulerComponent {

    private final QqChannelService qqChannelService;

    public QqDeliverySchedulerComponent(QqChannelService qqChannelService) {
        this.qqChannelService = qqChannelService;
    }

    @Scheduled(fixedDelayString = "${autox.qq.scan-delay-ms:2500}", initialDelay = 6000)
    public void tickQqDeliveries() {
        try {
            qqChannelService.processDueScheduledTasksAndDeliveries();
        } catch (Exception ex) {
            log.error("QQ 定时调度与消息投递执行异常", ex);
        }
    }
}
