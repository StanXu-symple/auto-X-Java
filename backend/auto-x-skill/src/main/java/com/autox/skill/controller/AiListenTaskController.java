package com.autox.skill.controller;

import com.autox.common.components.AdminContextComponent;
import com.autox.common.constant.ApiPathConstants;
import com.autox.common.dto.AdminPrincipal;
import com.autox.common.vo.PaginatedVO;
import com.autox.skill.dto.SkillRequestsDTO;
import com.autox.skill.service.AiListenTaskService;
import com.autox.skill.vo.SkillResponsesVO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

/**
 * Auto-X AI 监听任务配置、预览、队列决策与历史回填控制器
 */
@RestController
@RequestMapping(ApiPathConstants.API_V1_PREFIX + "/ai/listen-tasks")
public class AiListenTaskController {

    private final AiListenTaskService listenTaskService;
    private final AdminContextComponent adminContextComponent;

    public AiListenTaskController(AiListenTaskService listenTaskService,
                                  AdminContextComponent adminContextComponent) {
        this.listenTaskService = listenTaskService;
        this.adminContextComponent = adminContextComponent;
    }

    @GetMapping
    public SkillResponsesVO.ListenTaskPageVO queryListenTasks(
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "15") int pageSize,
            @RequestParam(name = "q", required = false) String query,
            @RequestParam(name = "state", required = false) String state,
            @RequestParam(name = "monitored_user_id", required = false) Integer monitoredUserId,
            @RequestParam(name = "include_archived", required = false) Boolean includeArchived) {
        return listenTaskService.listListenTasks(page, pageSize, query, state, monitoredUserId, includeArchived);
    }

    @GetMapping("/{id}")
    public SkillResponsesVO.ListenTaskVO queryDetail(@PathVariable("id") Long id) {
        return listenTaskService.getListenTaskDetail(id);
    }

    @PostMapping
    public SkillResponsesVO.ListenTaskVO addListenTask(@Valid @RequestBody SkillRequestsDTO.ListenTaskSaveDTO body) {
        AdminPrincipal admin = adminContextComponent.getRequiredAdmin();
        return listenTaskService.createListenTask(admin.getId(), body);
    }

    @PatchMapping("/{id}")
    public SkillResponsesVO.ListenTaskVO modifyListenTask(@PathVariable("id") Long id,
                                                          @Valid @RequestBody SkillRequestsDTO.ListenTaskSaveDTO body) {
        return listenTaskService.updateListenTask(id, body);
    }

    @PostMapping("/{id}/pause")
    public SkillResponsesVO.ListenTaskVO pauseTask(@PathVariable("id") Long id) {
        return listenTaskService.pauseListenTask(id);
    }

    @PostMapping("/{id}/resume")
    public SkillResponsesVO.ListenTaskVO resumeTask(@PathVariable("id") Long id) {
        return listenTaskService.resumeListenTask(id);
    }

    @PostMapping("/{id}/archive")
    public SkillResponsesVO.ListenTaskVO archiveTask(@PathVariable("id") Long id) {
        return listenTaskService.archiveListenTask(id);
    }

    @PostMapping("/{id}/queue-decision")
    public SkillResponsesVO.ListenTaskVO handleQueueDecision(
            @PathVariable("id") Long id,
            @Valid @RequestBody SkillRequestsDTO.QueueDecisionRequestDTO body) {
        return listenTaskService.applyQueueDecision(id, body);
    }

    @PostMapping("/preview")
    public SkillResponsesVO.ListenTaskPreviewResultVO previewMatches(
            @RequestBody SkillRequestsDTO.ListenTaskPreviewDTO body) {
        return listenTaskService.previewListenTask(body);
    }

    @PostMapping("/{id}/backfills")
    public SkillResponsesVO.BackfillVO requestBackfill(
            @PathVariable("id") Long id,
            @Valid @RequestBody SkillRequestsDTO.BackfillCreateDTO body) {
        return listenTaskService.createBackfill(id, body);
    }

    @GetMapping("/{id}/backfills")
    public PaginatedVO<SkillResponsesVO.BackfillVO> queryBackfills(
            @PathVariable("id") Long id,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "15") int pageSize) {
        return listenTaskService.listBackfills(id, page, pageSize);
    }

    @GetMapping("/{id}/events")
    public PaginatedVO<SkillResponsesVO.ListenTaskEventVO> queryEvents(
            @PathVariable("id") Long id,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "15") int pageSize) {
        return listenTaskService.listEvents(id, page, pageSize);
    }
}
