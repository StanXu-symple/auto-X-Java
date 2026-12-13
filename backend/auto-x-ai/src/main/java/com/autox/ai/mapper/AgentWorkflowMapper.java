package com.autox.ai.mapper;

import com.autox.ai.entity.AgentEntities;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/**
 * Agent 节点、流程编排与运行实例 Mapper 接口（SQL 定义位于 resources/mapper/ai/AgentWorkflowMapper.xml）
 */
@Mapper
public interface AgentWorkflowMapper extends BaseMapper<AgentEntities.NodeEntity> {

    int insertNodeWithJson(AgentEntities.NodeEntity entity);

    int updateNodeWithJson(AgentEntities.NodeEntity entity);

    int insertWorkflow(AgentEntities.WorkflowEntity entity);

    int updateWorkflow(AgentEntities.WorkflowEntity entity);

    AgentEntities.WorkflowEntity selectWorkflowById(@Param("id") Integer id);

    List<AgentEntities.WorkflowEntity> selectWorkflowsPage(@Param("active") Boolean active,
                                                           @Param("offset") int offset,
                                                           @Param("limit") int limit);

    long countWorkflows(@Param("active") Boolean active);

    int deleteWorkflowSteps(@Param("workflowId") Integer workflowId);

    int insertWorkflowStep(AgentEntities.WorkflowStepEntity entity);

    List<Integer> selectOrderedNodeIdsByWorkflow(@Param("workflowId") Integer workflowId);

    int insertWorkflowRunWithJson(AgentEntities.WorkflowRunEntity entity);

    int updateWorkflowRunWithJson(AgentEntities.WorkflowRunEntity entity);

    AgentEntities.WorkflowRunEntity selectRunById(@Param("runId") String runId);

    AgentEntities.WorkflowRunEntity selectRunByAdminAndRequest(@Param("adminId") Integer adminId,
                                                               @Param("requestId") String requestId);

    List<AgentEntities.WorkflowRunEntity> selectRunsPage(@Param("adminId") Integer adminId,
                                                         @Param("workflowId") Integer workflowId,
                                                         @Param("articleId") Long articleId,
                                                         @Param("offset") int offset,
                                                         @Param("limit") int limit);

    long countRuns(@Param("adminId") Integer adminId,
                   @Param("workflowId") Integer workflowId,
                   @Param("articleId") Long articleId);

    AgentEntities.WorkflowRunEntity claimOneDueRun(@Param("now") Instant now,
                                                   @Param("leaseUntil") Instant leaseUntil,
                                                   @Param("claimToken") String claimToken);

    int insertStepRunWithJson(AgentEntities.WorkflowStepRunEntity entity);

    int updateStepRunWithJson(AgentEntities.WorkflowStepRunEntity entity);

    List<AgentEntities.WorkflowStepRunEntity> selectStepRunsByRunId(@Param("runId") String runId);
}
