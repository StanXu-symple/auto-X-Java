package com.autox.ai.components;

import com.autox.ai.service.AgentChatService;
import com.autox.ai.service.AgentWorkflowService;
import com.autox.ai.service.AiGenerationService;
import com.autox.ai.service.ArticlePublishService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.Executor;

import static com.autox.ai.config.AiExecutorConfig.AI_WORKER_EXECUTOR_BEAN;

/**
 * AI 后台任务统一调度器组件（原 ai-worker 去微服务化后台执行循环）
 * 统一调度历史回填扫描、草稿创作、提示词自动生成、智能体对话执行、Agent 流程执行、自动发布对账及过期对话清理
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "autox.ai", name = "scheduler-enabled", havingValue = "true", matchIfMissing = true)
public class AiBackgroundWorkerScheduler {

    private final AiGenerationService aiGenerationService;
    private final AgentChatService agentChatService;
    private final AgentWorkflowService agentWorkflowService;
    private final ArticlePublishService articlePublishService;
    private final Executor aiExecutor;

    public AiBackgroundWorkerScheduler(AiGenerationService aiGenerationService,
                                       AgentChatService agentChatService,
                                       AgentWorkflowService agentWorkflowService,
                                       ArticlePublishService articlePublishService,
                                       @Qualifier(AI_WORKER_EXECUTOR_BEAN) Executor aiExecutor) {
        this.aiGenerationService = aiGenerationService;
        this.agentChatService = agentChatService;
        this.agentWorkflowService = agentWorkflowService;
        this.articlePublishService = articlePublishService;
        this.aiExecutor = aiExecutor;
    }

    /**
     * 高频消费智能体对话与提示词生成任务（每 1.5 秒）
     */
    @Scheduled(fixedDelayString = "${autox.ai.interactive-delay-ms:1500}", initialDelay = 4000)
    public void tickInteractiveAiTasks() {
        aiExecutor.execute(() -> {
            try {
                agentChatService.processNextDueTurn();
                aiGenerationService.processNextDuePromptGeneration();
            } catch (Exception ex) {
                log.error("智能体交互任务调度异常", ex);
            }
        });
    }

    /**
     * 消费草稿生成、历史回填与 Agent 流程运行任务（每 3 秒）
     */
    @Scheduled(fixedDelayString = "${autox.ai.generation-delay-ms:3000}", initialDelay = 6000)
    public void tickBatchAiTasks() {
        aiExecutor.execute(() -> {
            try {
                aiGenerationService.processPendingBackfills();
                aiGenerationService.processNextDueGenerationJob();
                agentWorkflowService.processNextDueWorkflowRun();
            } catch (Exception ex) {
                log.error("AI 批量创作与流程编排调度异常", ex);
            }
        });
    }

    /**
     * 推进 AI 自动发布分发及小红书结果兜底对账（每 5 秒）
     */
    @Scheduled(fixedDelayString = "${autox.ai.publish-delay-ms:5000}", initialDelay = 8000)
    public void tickAutoPublishDispatches() {
        try {
            articlePublishService.processDueAutoPublishDispatches();
        } catch (Exception ex) {
            log.error("自动发布分发与对账调度异常", ex);
        }
    }

    /**
     * 每小时自动清理超过保留期的非活动智能体对话
     */
    @Scheduled(fixedDelayString = "${autox.ai.cleanup-delay-ms:3600000}", initialDelay = 60000)
    public void tickConversationRetentionCleanup() {
        try {
            agentChatService.cleanupExpiredInactiveConversations();
        } catch (Exception ex) {
            log.error("清理过期智能体对话异常", ex);
        }
    }
}
