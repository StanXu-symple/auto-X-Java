package com.autox.ai.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.Instant;

/**
 * 智能体对话与 Agent 节点/流程编排相关持久化实体集合
 */
public final class AgentEntities {

    private AgentEntities() {
    }

    @Data
    @TableName("agent_conversations")
    public static class ConversationEntity {
        @TableId(value = "id", type = IdType.INPUT)
        private String id;
        private Integer adminId;
        private String title;
        private Instant createdAt;
        private Instant updatedAt;
    }

    @Data
    @TableName("agent_turns")
    public static class TurnEntity {
        @TableId(value = "id", type = IdType.INPUT)
        private String id;
        private String conversationId;
        private String requestId;
        private Integer sequence;
        private String content;
        private String skillSnapshot;
        private String configSnapshot;
        private String status;
        private Integer attempts;
        private String claimToken;
        private Instant leaseExpiresAt;
        private String reply;
        private String article;
        private String error;
        private Long articleId;
        private Instant createdAt;
        private Instant updatedAt;
    }

    @Data
    @TableName("ai_agent_nodes")
    public static class NodeEntity {
        @TableId(type = IdType.AUTO)
        private Integer id;
        private String name;
        private String description;
        private String nodeType;
        private String skillIds;
        private Boolean isActive;
        private Integer version;
        private Instant createdAt;
        private Instant updatedAt;
    }

    @Data
    @TableName("ai_agent_workflows")
    public static class WorkflowEntity {
        @TableId(type = IdType.AUTO)
        private Integer id;
        private String name;
        private String description;
        private Boolean isActive;
        private Integer version;
        private Instant createdAt;
        private Instant updatedAt;
    }

    @Data
    @TableName("ai_agent_workflow_steps")
    public static class WorkflowStepEntity {
        @TableId(type = IdType.AUTO)
        private Long id;
        private Integer workflowId;
        private Integer nodeId;
        private Integer position;
        private Instant createdAt;
    }

    @Data
    @TableName("agent_workflow_runs")
    public static class WorkflowRunEntity {
        @TableId(value = "id", type = IdType.INPUT)
        private String id;
        private Integer adminId;
        private String requestId;
        private String requestHash;
        private Integer workflowId;
        private String workflowName;
        private Integer workflowVersion;
        private String inputText;
        private String sourceSnapshot;
        private String workflowSnapshot;
        private String configSnapshot;
        private String status;
        private Integer currentPosition;
        private String claimToken;
        private Instant leaseExpiresAt;
        private Instant nextAttemptAt;
        private String error;
        private Long articleId;
        private Instant createdAt;
        private Instant updatedAt;
        private Instant completedAt;
    }

    @Data
    @TableName("agent_workflow_step_runs")
    public static class WorkflowStepRunEntity {
        private String runId;
        private Integer position;
        private String nodeName;
        private String nodeType;
        private String status;
        private Integer attempts;
        private String output;
        private String usage;
        private String error;
        private Instant startedAt;
        private Instant completedAt;
    }
}
