package com.autox.qq.components;

import com.autox.common.components.NewTweetIngestedHandler;
import com.autox.common.dto.IngestedTweetEventDTO;
import com.autox.common.dto.NewTweetsIngestedEvent;
import com.autox.qq.service.QqChannelService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 新推文入库 QQ 群通知处理器实现类
 * 通过监听 NewTweetsIngestedEvent 领域事件实现与轮询模块的单向无环解耦，当新推文入库时自动投递至匹配的 QQ 群目标
 */
@Slf4j
@Component
public class QqTweetNotificationHandlerImpl implements NewTweetIngestedHandler {

    private final QqChannelService qqChannelService;

    public QqTweetNotificationHandlerImpl(QqChannelService qqChannelService) {
        this.qqChannelService = qqChannelService;
    }

    /**
     * 监听新推文入库领域事件，隔离单处理器异常以避免影响其他下游订阅方
     */
    @EventListener
    public void handleNewTweetsEvent(NewTweetsIngestedEvent event) {
        if (event == null || event.getTweets().isEmpty()) {
            return;
        }
        try {
            onNewTweetsIngested(event.getTweets());
        } catch (Exception ex) {
            log.error("QQ 群新推文通知处理器执行异常: count={}", event.getTweets().size(), ex);
        }
    }

    @Override
    public void onNewTweetsIngested(List<IngestedTweetEventDTO> newlyInsertedTweets) {
        qqChannelService.enqueueMatchingTargetsForTweets(newlyInsertedTweets);
    }
}
