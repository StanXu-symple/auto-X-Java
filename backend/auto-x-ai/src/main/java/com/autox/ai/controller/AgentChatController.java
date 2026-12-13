package com.autox.ai.controller;

import com.autox.ai.dto.AiRequestsDTO;
import com.autox.ai.service.AgentChatService;
import com.autox.ai.vo.AiResponsesVO;
import com.autox.common.components.AdminContextComponent;
import com.autox.common.constant.ApiPathConstants;
import com.autox.common.vo.MessageVO;
import com.autox.common.vo.PaginatedVO;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Map;

/**
 * Auto-X 智能体多轮文章对话与 SSE 流式增量推送控制器
 */
@RestController
@RequestMapping(ApiPathConstants.API_V1_PREFIX + "/agent-chat")
public class AgentChatController {

    private final AgentChatService agentChatService;
    private final AdminContextComponent adminContext;

    public AgentChatController(AgentChatService agentChatService,
                               AdminContextComponent adminContext) {
        this.agentChatService = agentChatService;
        this.adminContext = adminContext;
    }

    @GetMapping("/conversations")
    public PaginatedVO<AiResponsesVO.AgentConversationVO> queryConversations(
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "30") int pageSize) {
        Integer adminId = adminContext.getRequiredAdmin().getId();
        return agentChatService.listConversations(adminId, page, pageSize);
    }

    @PostMapping("/conversations")
    public AiResponsesVO.AgentConversationVO newConversation() {
        Integer adminId = adminContext.getRequiredAdmin().getId();
        return agentChatService.createConversation(adminId);
    }

    @GetMapping("/conversations/{id}")
    public AiResponsesVO.AgentConversationDetailVO queryConversationDetail(@PathVariable("id") String id) {
        Integer adminId = adminContext.getRequiredAdmin().getId();
        return agentChatService.getConversationDetail(adminId, id);
    }

    @DeleteMapping("/conversations/{id}")
    public MessageVO removeConversation(@PathVariable("id") String id) {
        Integer adminId = adminContext.getRequiredAdmin().getId();
        agentChatService.deleteConversation(adminId, id);
        return MessageVO.of("对话及其历史消息已删除");
    }

    @PostMapping("/conversations/{id}/messages")
    public ResponseEntity<AiResponsesVO.AgentTurnVO> sendTurnMessage(
            @PathVariable("id") String id,
            @Valid @RequestBody AiRequestsDTO.AgentChatSendMessageDTO body) {
        Integer adminId = adminContext.getRequiredAdmin().getId();
        AiResponsesVO.AgentTurnVO turn = agentChatService.submitMessage(adminId, id, body);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(turn);
    }

    @GetMapping(value = "/conversations/{id}/messages/{turnId}/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter openTurnStream(@PathVariable("id") String id,
                                     @PathVariable("turnId") String turnId) {
        Integer adminId = adminContext.getRequiredAdmin().getId();
        return agentChatService.streamTurnEvents(adminId, id, turnId);
    }

    @PostMapping("/conversations/{id}/messages/{turnId}/cancel")
    public AiResponsesVO.AgentTurnVO cancelTurn(@PathVariable("id") String id,
                                                @PathVariable("turnId") String turnId) {
        Integer adminId = adminContext.getRequiredAdmin().getId();
        return agentChatService.cancelTurn(adminId, id, turnId);
    }

    @PostMapping("/conversations/{id}/messages/{turnId}/retry")
    public AiResponsesVO.AgentTurnVO retryTurn(@PathVariable("id") String id,
                                               @PathVariable("turnId") String turnId) {
        Integer adminId = adminContext.getRequiredAdmin().getId();
        return agentChatService.retryTurn(adminId, id, turnId);
    }

    @PostMapping("/conversations/{id}/messages/{turnId}/article")
    public Map<String, String> saveTurnAsArticle(@PathVariable("id") String id,
                                                 @PathVariable("turnId") String turnId) {
        Integer adminId = adminContext.getRequiredAdmin().getId();
        return agentChatService.saveTurnToArticles(adminId, id, turnId);
    }
}
