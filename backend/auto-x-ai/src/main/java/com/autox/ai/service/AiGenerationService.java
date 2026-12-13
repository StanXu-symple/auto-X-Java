package com.autox.ai.service;

import com.autox.ai.dto.AiRequestsDTO;
import com.autox.ai.vo.AiResponsesVO;
import com.autox.common.dto.IngestedTweetEventDTO;
import com.autox.common.vo.PaginatedVO;

import java.util.List;
import java.util.Map;

/**
 * AI 草稿生成、监听任务推文入队、历史回填扫描与提示词自动生成服务接口（面向接口编程）
 */
public interface AiGenerationService {

    /**
     * 内容流手动发起指定推文的 AI 创作任务
     */
    Map<String, Object> createManualJobForTweet(String platformTweetId, AiRequestsDTO.ManualTweetGenerateDTO request);

    /**
     * 新推文入库时自动匹配已启用监听任务并冻结配置快照入队
     */
    void enqueueListenTaskJobsForNewTweets(List<IngestedTweetEventDTO> tweets);

    /**
     * 后台推进待处理的历史回填记录（分批扫描推文入队）
     */
    void processPendingBackfills();

    /**
     * 消费一条到期的 AI 草稿生成任务（包含作者画像更新与自动发布分发 Outbox 初始化）
     */
    boolean processNextDueGenerationJob();

    PaginatedVO<AiResponsesVO.AiJobVO> listJobs(int page, int pageSize, String status, String triggerType, Long listenTaskId);

    PaginatedVO<AiResponsesVO.AiGenerationAttemptVO> listJobAttempts(Long jobId, int page, int pageSize);

    AiResponsesVO.AiJobVO retryJob(Long jobId);

    void deleteJob(Long jobId);

    AiResponsesVO.AiDraftVO updateDraft(Long draftId, AiRequestsDTO.DraftPatchDTO request);

    Map<String, Object> getUserAuthorProfile(Integer monitoredUserId);

    AiResponsesVO.PromptGenerationVO createPromptGeneration(Integer adminId, AiRequestsDTO.PromptGenerationCreateDTO request);

    AiResponsesVO.PromptGenerationVO getPromptGeneration(Integer adminId, String id);

    AiResponsesVO.PromptGenerationVO cancelPromptGeneration(Integer adminId, String id);

    boolean processNextDuePromptGeneration();
}
