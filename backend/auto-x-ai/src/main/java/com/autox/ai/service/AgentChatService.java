package com.autox.ai.service;

import com.autox.ai.dto.AiRequestsDTO;
import com.autox.ai.vo.AiResponsesVO;
import com.autox.common.vo.PaginatedVO;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Map;

/**
 * 智能体多轮文章对话、SSE 实时流式推送与历史自动保留清理服务接口（面向接口编程）
 */
public interface AgentChatService {

    PaginatedVO<AiResponsesVO.AgentConversationVO> listConversations(Integer adminId, int page, int pageSize);

    AiResponsesVO.AgentConversationVO createConversation(Integer adminId);

    AiResponsesVO.AgentConversationDetailVO getConversationDetail(Integer adminId, String conversationId);

    void deleteConversation(Integer adminId, String conversationId);

    AiResponsesVO.AgentTurnVO submitMessage(Integer adminId,
                                            String conversationId,
                                            AiRequestsDTO.AgentChatSendMessageDTO request);

    SseEmitter streamTurnEvents(Integer adminId, String conversationId, String turnId);

    AiResponsesVO.AgentTurnVO cancelTurn(Integer adminId, String conversationId, String turnId);

    AiResponsesVO.AgentTurnVO retryTurn(Integer adminId, String conversationId, String turnId);

    Map<String, String> saveTurnToArticles(Integer adminId, String conversationId, String turnId);

    boolean processNextDueTurn();

    void cleanupExpiredInactiveConversations();
}
