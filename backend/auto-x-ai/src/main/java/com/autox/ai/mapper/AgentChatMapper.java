package com.autox.ai.mapper;

import com.autox.ai.entity.AgentEntities;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/**
 * 智能体对话与消息轮次 Mapper 接口（SQL 定义位于 resources/mapper/ai/AgentChatMapper.xml）
 */
@Mapper
public interface AgentChatMapper extends BaseMapper<AgentEntities.ConversationEntity> {

    int insertTurnWithJson(AgentEntities.TurnEntity entity);

    int updateTurnResultWithJson(AgentEntities.TurnEntity entity);

    AgentEntities.TurnEntity selectTurnById(@Param("turnId") String turnId);

    AgentEntities.TurnEntity selectTurnByRequest(@Param("conversationId") String conversationId,
                                                 @Param("requestId") String requestId);

    List<AgentEntities.TurnEntity> selectTurnsByConversation(@Param("conversationId") String conversationId);

    int countActiveTurnsInConversation(@Param("conversationId") String conversationId);

    AgentEntities.TurnEntity claimOneDueTurn(@Param("now") Instant now,
                                             @Param("leaseUntil") Instant leaseUntil,
                                             @Param("claimToken") String claimToken);

    int deleteExpiredInactiveConversations(@Param("cutoff") Instant cutoff);
}
