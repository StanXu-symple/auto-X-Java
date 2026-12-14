package com.autox.ai.components;

import com.autox.ai.service.AiGenerationService;
import com.autox.common.components.NewTweetIngestedHandler;
import com.autox.common.dto.IngestedTweetEventDTO;
import com.autox.common.dto.NewTweetsIngestedEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 新推文入库 AI 监听任务触发处理器实现类
 * 通过监听 NewTweetsIngestedEvent 领域事件实现与轮询模块的单向无环解耦，在新推文入库后自动匹配启用中的 AI 监听任务并入队
 */
@Slf4j
@Component
public class AiListenTweetHandlerImpl implements NewTweetIngestedHandler {

    private final AiGenerationService aiGenerationService;

    public AiListenTweetHandlerImpl(AiGenerationService aiGenerationService) {
        this.aiGenerationService = aiGenerationService;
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
            log.error("AI 监听任务新推文处理器执行异常: count={}", event.getTweets().size(), ex);
        }
    }

    @Override
    public void onNewTweetsIngested(List<IngestedTweetEventDTO> newlyInsertedTweets) {
        aiGenerationService.enqueueListenTaskJobsForNewTweets(newlyInsertedTweets);
    }
}
