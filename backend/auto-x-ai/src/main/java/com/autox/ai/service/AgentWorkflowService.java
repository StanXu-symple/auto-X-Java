package com.autox.ai.service;

import com.autox.ai.dto.AiRequestsDTO;
import com.autox.ai.vo.AiResponsesVO;
import com.autox.common.vo.PaginatedVO;

import java.util.Map;

/**
 * Agent 节点管理、流程编排与顺序运行实例服务接口（面向接口编程）
 */
public interface AgentWorkflowService {

    PaginatedVO<AiResponsesVO.AgentNodeVO> listNodes(int page, int pageSize, Boolean active);

    AiResponsesVO.AgentNodeVO createNode(AiRequestsDTO.AgentNodeSaveDTO request);

    AiResponsesVO.AgentNodeVO updateNode(Integer id, AiRequestsDTO.AgentNodeSaveDTO request);

    void disableNode(Integer id);

    PaginatedVO<AiResponsesVO.AgentWorkflowVO> listWorkflows(int page, int pageSize, Boolean active);

    AiResponsesVO.AgentWorkflowVO getWorkflow(Integer id);

    AiResponsesVO.AgentWorkflowVO createWorkflow(AiRequestsDTO.AgentWorkflowSaveDTO request);

    AiResponsesVO.AgentWorkflowVO updateWorkflow(Integer id, AiRequestsDTO.AgentWorkflowSaveDTO request);

    void disableWorkflow(Integer id);

    AiResponsesVO.WorkflowRunVO createWorkflowRun(Integer adminId, AiRequestsDTO.AgentWorkflowRunCreateDTO request);

    PaginatedVO<AiResponsesVO.WorkflowRunVO> listWorkflowRuns(Integer adminId,
                                                              int page,
                                                              int pageSize,
                                                              Integer workflowId,
                                                              Long articleId);

    AiResponsesVO.WorkflowRunDetailVO getWorkflowRunDetail(Integer adminId, String runId);

    void cancelWorkflowRun(Integer adminId, String runId);

    void retryWorkflowRun(Integer adminId, String runId);

    Map<String, Object> saveRunArticleDraft(Integer adminId, String runId);

    boolean processNextDueWorkflowRun();
}
