package com.autox.ai.controller;

import com.autox.ai.dto.AiRequestsDTO;
import com.autox.ai.service.AgentWorkflowService;
import com.autox.ai.vo.AiResponsesVO;
import com.autox.common.components.AdminContextComponent;
import com.autox.common.constant.ApiPathConstants;
import com.autox.common.vo.MessageVO;
import com.autox.common.vo.PaginatedVO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Auto-X Agent 节点定义、工作流编排与顺序运行记录控制器
 */
@RestController
@RequestMapping(ApiPathConstants.API_V1_PREFIX + "/ai")
public class AgentWorkflowController {

    private final AgentWorkflowService workflowService;
    private final AdminContextComponent adminContext;

    public AgentWorkflowController(AgentWorkflowService workflowService,
                                   AdminContextComponent adminContext) {
        this.workflowService = workflowService;
        this.adminContext = adminContext;
    }

    @GetMapping("/agent-nodes")
    public PaginatedVO<AiResponsesVO.AgentNodeVO> queryNodes(
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "15") int pageSize,
            @RequestParam(name = "active", required = false) Boolean active) {
        return workflowService.listNodes(page, pageSize, active);
    }

    @PostMapping("/agent-nodes")
    public AiResponsesVO.AgentNodeVO addNode(@Valid @RequestBody AiRequestsDTO.AgentNodeSaveDTO body) {
        return workflowService.createNode(body);
    }

    @PatchMapping("/agent-nodes/{id}")
    public AiResponsesVO.AgentNodeVO modifyNode(@PathVariable("id") Integer id,
                                                @Valid @RequestBody AiRequestsDTO.AgentNodeSaveDTO body) {
        return workflowService.updateNode(id, body);
    }

    @DeleteMapping("/agent-nodes/{id}")
    public MessageVO deactivateNode(@PathVariable("id") Integer id) {
        workflowService.disableNode(id);
        return MessageVO.of("Agent 节点已停用");
    }

    @GetMapping("/agent-workflows")
    public PaginatedVO<AiResponsesVO.AgentWorkflowVO> queryWorkflows(
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "15") int pageSize,
            @RequestParam(name = "active", required = false) Boolean active) {
        return workflowService.listWorkflows(page, pageSize, active);
    }

    @GetMapping("/agent-workflows/{id}")
    public AiResponsesVO.AgentWorkflowVO querySingleWorkflow(@PathVariable("id") Integer id) {
        return workflowService.getWorkflow(id);
    }

    @PostMapping("/agent-workflows")
    public AiResponsesVO.AgentWorkflowVO addWorkflow(@Valid @RequestBody AiRequestsDTO.AgentWorkflowSaveDTO body) {
        return workflowService.createWorkflow(body);
    }

    @PutMapping("/agent-workflows/{id}")
    public AiResponsesVO.AgentWorkflowVO modifyWorkflow(@PathVariable("id") Integer id,
                                                        @Valid @RequestBody AiRequestsDTO.AgentWorkflowSaveDTO body) {
        return workflowService.updateWorkflow(id, body);
    }

    @DeleteMapping("/agent-workflows/{id}")
    public MessageVO deactivateWorkflow(@PathVariable("id") Integer id) {
        workflowService.disableWorkflow(id);
        return MessageVO.of("Agent 流程已停用");
    }

    @PostMapping("/agent-workflow-runs")
    public AiResponsesVO.WorkflowRunVO startRun(@Valid @RequestBody AiRequestsDTO.AgentWorkflowRunCreateDTO body) {
        Integer adminId = adminContext.getRequiredAdmin().getId();
        return workflowService.createWorkflowRun(adminId, body);
    }

    @GetMapping("/agent-workflow-runs")
    public PaginatedVO<AiResponsesVO.WorkflowRunVO> queryRuns(
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "15") int pageSize,
            @RequestParam(name = "workflow_id", required = false) Integer workflowId,
            @RequestParam(name = "article_id", required = false) Long articleId) {
        Integer adminId = adminContext.getRequiredAdmin().getId();
        return workflowService.listWorkflowRuns(adminId, page, pageSize, workflowId, articleId);
    }

    @GetMapping("/agent-workflow-runs/{id}")
    public AiResponsesVO.WorkflowRunDetailVO queryRunDetail(@PathVariable("id") String id) {
        Integer adminId = adminContext.getRequiredAdmin().getId();
        return workflowService.getWorkflowRunDetail(adminId, id);
    }

    @PostMapping("/agent-workflow-runs/{id}/cancel")
    public MessageVO cancelRun(@PathVariable("id") String id) {
        Integer adminId = adminContext.getRequiredAdmin().getId();
        workflowService.cancelWorkflowRun(adminId, id);
        return MessageVO.of("流程运行已取消");
    }

    @PostMapping("/agent-workflow-runs/{id}/retry")
    public MessageVO retryRun(@PathVariable("id") String id) {
        Integer adminId = adminContext.getRequiredAdmin().getId();
        workflowService.retryWorkflowRun(adminId, id);
        return MessageVO.of("流程运行已重新排队");
    }

    @PostMapping("/agent-workflow-runs/{id}/article")
    public Map<String, Object> saveRunDraftToArticles(@PathVariable("id") String id) {
        Integer adminId = adminContext.getRequiredAdmin().getId();
        return workflowService.saveRunArticleDraft(adminId, id);
    }
}
