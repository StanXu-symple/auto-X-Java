package com.autox.ai.controller;

import com.autox.ai.dto.AiRequestsDTO;
import com.autox.ai.service.AiGenerationService;
import com.autox.ai.vo.AiResponsesVO;
import com.autox.common.components.AdminContextComponent;
import com.autox.common.constant.ApiPathConstants;
import com.autox.common.vo.MessageVO;
import com.autox.common.vo.PaginatedVO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Auto-X AI 生成任务、草稿修订、作者画像与提示词自动生成控制器
 */
@RestController
@RequestMapping(ApiPathConstants.API_V1_PREFIX)
public class AiGenerationController {

    private final AiGenerationService generationService;
    private final AdminContextComponent adminContext;

    public AiGenerationController(AiGenerationService generationService,
                                  AdminContextComponent adminContext) {
        this.generationService = generationService;
        this.adminContext = adminContext;
    }

    @PostMapping("/tweets/{tweetId}/generate")
    public Map<String, Object> submitManualGenerate(@PathVariable("tweetId") String tweetId,
                                                    @RequestBody AiRequestsDTO.ManualTweetGenerateDTO body) {
        return generationService.createManualJobForTweet(tweetId, body);
    }

    @GetMapping("/ai/jobs")
    public PaginatedVO<AiResponsesVO.AiJobVO> queryJobs(
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "15") int pageSize,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "trigger_type", required = false) String triggerType,
            @RequestParam(name = "listen_task_id", required = false) Long listenTaskId) {
        return generationService.listJobs(page, pageSize, status, triggerType, listenTaskId);
    }

    @GetMapping("/ai/jobs/{id}/attempts")
    public PaginatedVO<AiResponsesVO.AiGenerationAttemptVO> queryAttempts(
            @PathVariable("id") Long id,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "15") int pageSize) {
        return generationService.listJobAttempts(id, page, pageSize);
    }

    @PostMapping("/ai/jobs/{id}/retry")
    public AiResponsesVO.AiJobVO retryFailedJob(@PathVariable("id") Long id) {
        return generationService.retryJob(id);
    }

    @DeleteMapping("/ai/jobs/{id}")
    public MessageVO removeJob(@PathVariable("id") Long id) {
        generationService.deleteJob(id);
        return MessageVO.of("AI 生成记录已删除");
    }

    @PatchMapping("/ai/drafts/{id}")
    public AiResponsesVO.AiDraftVO modifyDraft(@PathVariable("id") Long id,
                                               @RequestBody AiRequestsDTO.DraftPatchDTO body) {
        return generationService.updateDraft(id, body);
    }

    @GetMapping("/ai/users/{userId}/profile")
    public Map<String, Object> queryAuthorProfile(@PathVariable("userId") Integer userId) {
        return generationService.getUserAuthorProfile(userId);
    }

    @PostMapping("/ai/prompt-generations")
    public AiResponsesVO.PromptGenerationVO submitPromptGen(
            @Valid @RequestBody AiRequestsDTO.PromptGenerationCreateDTO body) {
        Integer adminId = adminContext.getRequiredAdmin().getId();
        return generationService.createPromptGeneration(adminId, body);
    }

    @GetMapping("/ai/prompt-generations/{id}")
    public AiResponsesVO.PromptGenerationVO queryPromptGen(@PathVariable("id") String id) {
        Integer adminId = adminContext.getRequiredAdmin().getId();
        return generationService.getPromptGeneration(adminId, id);
    }

    @PostMapping("/ai/prompt-generations/{id}/cancel")
    public AiResponsesVO.PromptGenerationVO cancelPromptGen(@PathVariable("id") String id) {
        Integer adminId = adminContext.getRequiredAdmin().getId();
        return generationService.cancelPromptGeneration(adminId, id);
    }
}
