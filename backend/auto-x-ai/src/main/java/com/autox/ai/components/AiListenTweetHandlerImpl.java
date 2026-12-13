package com.autox.ai.components;

import com.autox.ai.service.AiGenerationService;
import com.autox.common.components.NewTweetIngestedHandler;
import com.autox.common.dto.IngestedTweetEventDTO;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 新推文入库 AI 监听任务触发处理器实现类
 * 实现 auto-x-common 的 NewTweetIngestedHandler 接口，在新推文入库后自动匹配启用中的 AI 监听任务并入队
 */
@Component
public class AiListenTweetHandlerImpl implements NewTweetIngestedHandler {

    private final AiGenerationService aiGenerationService;

    public AiListenTweetHandlerImpl(AiGenerationService aiGenerationService) {
        this.aiGenerationService = aiGenerationService;
    }

    @Override
    public void onNewTweetsIngested(List<IngestedTweetEventDTO> newlyInsertedTweets) {
        aiGenerationService.enqueueListenTaskJobsForNewTweets(newlyInsertedTweets);
    }
}
