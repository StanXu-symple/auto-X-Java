package com.autox.qq.components;

import com.autox.common.components.NewTweetIngestedHandler;
import com.autox.common.dto.IngestedTweetEventDTO;
import com.autox.qq.service.QqChannelService;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 新推文入库 QQ 群通知处理器实现类
 * 实现 auto-x-common 提供的 NewTweetIngestedHandler 接口，当轮询模块写入新推文时自动投递至匹配的 QQ 群目标
 */
@Component
public class QqTweetNotificationHandlerImpl implements NewTweetIngestedHandler {

    private final QqChannelService qqChannelService;

    public QqTweetNotificationHandlerImpl(QqChannelService qqChannelService) {
        this.qqChannelService = qqChannelService;
    }

    @Override
    public void onNewTweetsIngested(List<IngestedTweetEventDTO> newlyInsertedTweets) {
        qqChannelService.enqueueMatchingTargetsForTweets(newlyInsertedTweets);
    }
}
