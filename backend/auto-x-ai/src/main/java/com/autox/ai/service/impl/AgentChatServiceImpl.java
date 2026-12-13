package com.autox.ai.service.impl;

import com.autox.ai.components.AgentChatSseHubComponent;
import com.autox.ai.components.AiModelProviderClient;
import com.autox.ai.constant.AiConstants;
import com.autox.ai.dto.AiRequestsDTO;
import com.autox.ai.entity.AgentEntities;
import com.autox.ai.entity.AiDraftEntity;
import com.autox.ai.enums.AiEnums.AiJobStatusEnum;
import com.autox.ai.enums.AiEnums.ArticlePublishStatusEnum;
import com.autox.ai.enums.AiEnums.ArticleSourceEnum;
import com.autox.ai.mapper.AgentChatMapper;
import com.autox.ai.mapper.AiDraftArticleMapper;
import com.autox.ai.service.AgentChatService;
import com.autox.ai.service.AiDataSourceService;
import com.autox.ai.vo.AiResponsesVO;
import com.autox.common.components.JsonComponent;
import com.autox.common.enums.ErrorCodeEnum;
import com.autox.common.exception.BusinessException;
import com.autox.common.vo.PaginatedVO;
import com.autox.skill.entity.AiSettingEntity;
import com.autox.skill.entity.AiSkillEntity;
import com.autox.skill.service.AiSkillService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 智能体文章创作多轮对话服务实现类
 *
 * 核心流式与状态控制：
 * 1. 每会话单活跃消息保护：通过数据库局部唯一索引 uq_agent_turn_active 与前置计数双重阻止并发提交；
 * 2. 幂等重发保护：同一会话重发相同 request_id 与相同内容直接返回原消息，篡改内容则返回 409 冲突；
 * 3. 租约令牌围栏：后台线程通过 claimToken 写回结果，若用户在生成中途点击取消或删除了会话，迟到的模型响应将被静默丢弃。
 */
@Slf4j
@Service
public class AgentChatServiceImpl implements AgentChatService {

    private final AgentChatMapper chatMapper;
    private final AiDraftArticleMapper draftMapper;
    private final AiDataSourceService dataSourceService;
    private final AiSkillService skillService;
    private final AiModelProviderClient modelProviderClient;
    private final AgentChatSseHubComponent sseHub;
    private final JsonComponent jsonComponent;

    public AgentChatServiceImpl(AgentChatMapper chatMapper,
                                AiDraftArticleMapper draftMapper,
                                AiDataSourceService dataSourceService,
                                AiSkillService skillService,
                                AiModelProviderClient modelProviderClient,
                                AgentChatSseHubComponent sseHub,
                                JsonComponent jsonComponent) {
        this.chatMapper = chatMapper;
        this.draftMapper = draftMapper;
        this.dataSourceService = dataSourceService;
        this.skillService = skillService;
        this.modelProviderClient = modelProviderClient;
        this.sseHub = sseHub;
        this.jsonComponent = jsonComponent;
    }

    @Override
    public PaginatedVO<AiResponsesVO.AgentConversationVO> listConversations(Integer adminId, int page, int pageSize) {
        LambdaQueryWrapper<AgentEntities.ConversationEntity> wrapper = new LambdaQueryWrapper<AgentEntities.ConversationEntity>()
                .eq(AgentEntities.ConversationEntity::getAdminId, adminId)
                .orderByDesc(AgentEntities.ConversationEntity::getUpdatedAt);
        Page<AgentEntities.ConversationEntity> mpPage = chatMapper.selectPage(new Page<>(page, pageSize), wrapper);
        List<AiResponsesVO.AgentConversationVO> items = mpPage.getRecords().stream()
                .map(this::toConversationVO)
                .toList();
        return PaginatedVO.of(items, mpPage.getTotal(), page, pageSize);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AiResponsesVO.AgentConversationVO createConversation(Integer adminId) {
        Instant now = Instant.now();
        AgentEntities.ConversationEntity conv = new AgentEntities.ConversationEntity();
        conv.setId(UUID.randomUUID().toString());
        conv.setAdminId(adminId);
        conv.setTitle(AiConstants.DEFAULT_CONVERSATION_TITLE);
        conv.setCreatedAt(now);
        conv.setUpdatedAt(now);
        chatMapper.insert(conv);
        return toConversationVO(conv);
    }

    @Override
    public AiResponsesVO.AgentConversationDetailVO getConversationDetail(Integer adminId, String conversationId) {
        AgentEntities.ConversationEntity conv = getRequiredOwnedConversation(adminId, conversationId);
        List<AgentEntities.TurnEntity> turns = chatMapper.selectTurnsByConversation(conversationId);
        return AiResponsesVO.AgentConversationDetailVO.builder()
                .id(conv.getId())
                .title(conv.getTitle())
                .createdAt(conv.getCreatedAt())
                .updatedAt(conv.getUpdatedAt())
                .turns(turns.stream().map(this::toTurnVO).toList())
                .build();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteConversation(Integer adminId, String conversationId) {
        AgentEntities.ConversationEntity conv = getRequiredOwnedConversation(adminId, conversationId);
        List<String> turnIds = chatMapper.selectTurnsByConversation(conv.getId()).stream()
                .map(AgentEntities.TurnEntity::getId)
                .toList();
        chatMapper.deleteById(conv.getId());
        sseHub.clearConversationTurns(turnIds);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AiResponsesVO.AgentTurnVO submitMessage(Integer adminId,
                                                   String conversationId,
                                                   AiRequestsDTO.AgentChatSendMessageDTO request) {
        AgentEntities.ConversationEntity conv = getRequiredOwnedConversation(adminId, conversationId);
        AiSettingEntity setting = skillService.getAiSettingEntity();
        if (!Boolean.TRUE.equals(setting.getEnabled())) {
            throw new BusinessException(ErrorCodeEnum.CONFLICT, "AI 功能未开启，请先前往 AI 创作设置启用");
        }
        AiDataSourceService.ResolvedAiDataSource ds = dataSourceService.requireActiveDataSource();

        String cleanContent = request.getContent().trim();
        if (cleanContent.length() > AiConstants.MAX_CHAT_MESSAGE_CHARS) {
            throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "单条消息长度不能超过 20,000 字符");
        }

        AgentEntities.TurnEntity duplicate = chatMapper.selectTurnByRequest(conversationId, request.getRequestId().trim());
        if (duplicate != null) {
            if (!cleanContent.equals(duplicate.getContent())) {
                throw new BusinessException(ErrorCodeEnum.CONFLICT, "请求 ID 已被不同内容的消息占用");
            }
            return toTurnVO(duplicate);
        }

        if (chatMapper.countActiveTurnsInConversation(conversationId) > 0) {
            throw new BusinessException(ErrorCodeEnum.CONFLICT, "当前会话有一条消息正在生成中，请等待完成或先取消");
        }

        List<AgentEntities.TurnEntity> existingTurns = chatMapper.selectTurnsByConversation(conversationId);
        if (existingTurns.size() >= AiConstants.MAX_TURNS_PER_CONVERSATION) {
            throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "单个会话最多支持 100 轮消息，请新建对话");
        }

        List<AiSkillEntity> skills = skillService.resolveActiveSkillsInOrder(request.getSkillIds());
        List<Map<String, Object>> skillSnapshot = skills.stream().map(s -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", s.getId());
            m.put("name", s.getName());
            m.put("content_type", s.getContentType());
            m.put("version", s.getVersion());
            m.put("source_type", s.getSourceType());
            m.put("instructions", s.getInstructions());
            return m;
        }).toList();

        Instant now = Instant.now();
        int nextSeq = existingTurns.isEmpty() ? 1 : existingTurns.get(existingTurns.size() - 1).getSequence() + 1;

        AgentEntities.TurnEntity turn = new AgentEntities.TurnEntity();
        turn.setId(UUID.randomUUID().toString());
        turn.setConversationId(conversationId);
        turn.setRequestId(request.getRequestId().trim());
        turn.setSequence(nextSeq);
        turn.setContent(cleanContent);
        turn.setSkillSnapshot(jsonComponent.toJson(skillSnapshot));
        turn.setConfigSnapshot(jsonComponent.toJson(Map.of(
                "model", ds.model(),
                "language", setting.getLanguage(),
                "tone", setting.getTone(),
                "max_output_tokens", setting.getMaxOutputTokens(),
                "request_timeout_seconds", setting.getRequestTimeoutSeconds()
        )));
        turn.setStatus(AiJobStatusEnum.QUEUED.getCode());
        turn.setAttempts(0);
        turn.setCreatedAt(now);
        turn.setUpdatedAt(now);
        chatMapper.insertTurnWithJson(turn);

        if (nextSeq == 1 && AiConstants.DEFAULT_CONVERSATION_TITLE.equals(conv.getTitle())) {
            String autoTitle = cleanContent.replaceAll("\\s+", " ");
            conv.setTitle(autoTitle.length() > 32 ? autoTitle.substring(0, 32) + "..." : autoTitle);
        }
        conv.setUpdatedAt(now);
        chatMapper.updateById(conv);

        sseHub.publishStatus(turn.getId(), "queued", "已入队，等待 AI 处理", AiJobStatusEnum.QUEUED.getCode());
        return toTurnVO(turn);
    }

    @Override
    public SseEmitter streamTurnEvents(Integer adminId, String conversationId, String turnId) {
        getRequiredOwnedConversation(adminId, conversationId);
        AgentEntities.TurnEntity turn = getRequiredTurnInConversation(conversationId, turnId);
        return sseHub.subscribe(turn.getId(), turn.getStatus(), turn.getError());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AiResponsesVO.AgentTurnVO cancelTurn(Integer adminId, String conversationId, String turnId) {
        getRequiredOwnedConversation(adminId, conversationId);
        AgentEntities.TurnEntity turn = getRequiredTurnInConversation(conversationId, turnId);
        if (AiJobStatusEnum.QUEUED.getCode().equals(turn.getStatus())
                || AiJobStatusEnum.RUNNING.getCode().equals(turn.getStatus())) {
            turn.setStatus(AiJobStatusEnum.CANCELLED.getCode());
            turn.setClaimToken(null);
            turn.setLeaseExpiresAt(null);
            turn.setUpdatedAt(Instant.now());
            chatMapper.updateTurnResultWithJson(turn);
            sseHub.publishDone(turn.getId(), AiJobStatusEnum.CANCELLED.getCode());
        }
        return toTurnVO(turn);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AiResponsesVO.AgentTurnVO retryTurn(Integer adminId, String conversationId, String turnId) {
        AgentEntities.ConversationEntity conv = getRequiredOwnedConversation(adminId, conversationId);
        AgentEntities.TurnEntity turn = getRequiredTurnInConversation(conversationId, turnId);
        if (!AiJobStatusEnum.FAILED.getCode().equals(turn.getStatus())
                && !AiJobStatusEnum.CANCELLED.getCode().equals(turn.getStatus())) {
            throw new BusinessException(ErrorCodeEnum.CONFLICT, "仅失败或已取消的消息支持重试");
        }
        if (chatMapper.countActiveTurnsInConversation(conversationId) > 0) {
            throw new BusinessException(ErrorCodeEnum.CONFLICT, "会话中已有活跃消息正在运行");
        }
        Instant now = Instant.now();
        turn.setStatus(AiJobStatusEnum.QUEUED.getCode());
        turn.setError(null);
        turn.setReply(null);
        turn.setArticle(null);
        turn.setClaimToken(null);
        turn.setLeaseExpiresAt(null);
        turn.setUpdatedAt(now);
        chatMapper.updateTurnResultWithJson(turn);

        conv.setUpdatedAt(now);
        chatMapper.updateById(conv);
        sseHub.publishStatus(turn.getId(), "queued", "重新排队生成中", AiJobStatusEnum.QUEUED.getCode());
        return toTurnVO(turn);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, String> saveTurnToArticles(Integer adminId, String conversationId, String turnId) {
        getRequiredOwnedConversation(adminId, conversationId);
        AgentEntities.TurnEntity turn = getRequiredTurnInConversation(conversationId, turnId);
        if (turn.getArticleId() != null) {
            AiDraftEntity existing = draftMapper.selectById(turn.getArticleId());
            if (existing != null) {
                return Map.of("article_id", String.valueOf(existing.getId()));
            }
        }
        Map<String, Object> articleMap = jsonComponent.toMapOrEmpty(turn.getArticle());
        String title = String.valueOf(articleMap.getOrDefault("title", "")).trim();
        String content = String.valueOf(articleMap.getOrDefault("content", "")).trim();
        if (title.isEmpty() || content.isEmpty()) {
            throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "当前回复不包含可保存的完整文章草稿");
        }

        Instant now = Instant.now();
        AiDraftEntity draft = new AiDraftEntity();
        draft.setArticleSource(ArticleSourceEnum.AI.getCode());
        draft.setTitle(title);
        draft.setContent(content);
        draft.setExcerpt(articleMap.get("excerpt") != null ? String.valueOf(articleMap.get("excerpt")) : null);
        draft.setImages("[]");
        draft.setPublishStatus(ArticlePublishStatusEnum.UNPUBLISHED.getCode());
        draft.setMetadata(jsonComponent.toJson(Map.of(
                "agent_conversation_id", conversationId,
                "agent_turn_id", turnId
        )));
        draft.setRevision(1);
        draft.setCreatedAt(now);
        draft.setUpdatedAt(now);
        draftMapper.insertDraftWithJson(draft);

        turn.setArticleId(draft.getId());
        turn.setUpdatedAt(now);
        chatMapper.updateTurnResultWithJson(turn);
        return Map.of("article_id", String.valueOf(draft.getId()));
    }

    @Override
    public boolean processNextDueTurn() {
        Instant now = Instant.now();
        String claimToken = UUID.randomUUID().toString();
        AgentEntities.TurnEntity claimed = chatMapper.claimOneDueTurn(now, now.plusSeconds(180), claimToken);
        if (claimed == null) {
            return false;
        }

        sseHub.publishStatus(claimed.getId(), "thinking", "正在结合上下文与提示词创作", AiJobStatusEnum.RUNNING.getCode());
        try {
            AiDataSourceService.ResolvedAiDataSource ds = dataSourceService.requireActiveDataSource();
            AiSettingEntity setting = skillService.getAiSettingEntity();
            List<AgentEntities.TurnEntity> allTurns = chatMapper.selectTurnsByConversation(claimed.getConversationId());

            String sysPrompt = buildChatSystemPrompt(claimed.getSkillSnapshot(), setting);
            String userInput = buildChatHistoryInput(allTurns, claimed);

            AiModelProviderClient.ModelJsonCompletionResult res = modelProviderClient.streamJsonObject(
                    AiModelProviderClient.ModelCompletionRequest.builder()
                            .baseUrl(ds.baseUrl())
                            .plainApiKey(ds.plainApiKey())
                            .model(ds.model())
                            .systemInstructions(sysPrompt)
                            .userInput(userInput)
                            .reasoningEffort(setting.getReasoningEffort())
                            .maxOutputTokens(setting.getMaxOutputTokens())
                            .timeoutSeconds(setting.getRequestTimeoutSeconds())
                            .build(),
                    chunk -> sseHub.publishDelta(claimed.getId(), chunk.type(), chunk.delta())
            );

            AgentEntities.TurnEntity fresh = chatMapper.selectTurnById(claimed.getId());
            if (fresh == null || !claimToken.equals(fresh.getClaimToken())) {
                return true;
            }

            Map<String, Object> parsed = res.getParsedJson();
            String reply = String.valueOf(parsed.getOrDefault("reply", "已完成创作。"));
            Object articleObj = parsed.get("article");
            String articleJson = null;
            if (articleObj instanceof Map<?, ?> artMap
                    && artMap.get("title") != null && artMap.get("content") != null) {
                articleJson = jsonComponent.toJson(Map.of(
                        "title", String.valueOf(artMap.get("title")),
                        "excerpt", artMap.get("excerpt") != null ? String.valueOf(artMap.get("excerpt")) : "",
                        "content", String.valueOf(artMap.get("content"))
                ));
            }

            Instant doneAt = Instant.now();
            fresh.setStatus(AiJobStatusEnum.SUCCEEDED.getCode());
            fresh.setReply(reply);
            fresh.setArticle(articleJson);
            fresh.setError(null);
            fresh.setClaimToken(null);
            fresh.setLeaseExpiresAt(null);
            fresh.setUpdatedAt(doneAt);
            chatMapper.updateTurnResultWithJson(fresh);

            AgentEntities.ConversationEntity conv = chatMapper.selectById(fresh.getConversationId());
            if (conv != null) {
                conv.setUpdatedAt(doneAt);
                chatMapper.updateById(conv);
            }
            sseHub.publishDone(fresh.getId(), AiJobStatusEnum.SUCCEEDED.getCode());
        } catch (Exception ex) {
            AgentEntities.TurnEntity fresh = chatMapper.selectTurnById(claimed.getId());
            if (fresh != null && claimToken.equals(fresh.getClaimToken())) {
                String msg = ex.getMessage() != null && ex.getMessage().length() > 480
                        ? ex.getMessage().substring(0, 480)
                        : ex.getMessage();
                fresh.setStatus(AiJobStatusEnum.FAILED.getCode());
                fresh.setError(msg);
                fresh.setClaimToken(null);
                fresh.setLeaseExpiresAt(null);
                fresh.setUpdatedAt(Instant.now());
                chatMapper.updateTurnResultWithJson(fresh);
                sseHub.publishError(fresh.getId(), msg);
            }
        }
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cleanupExpiredInactiveConversations() {
        Instant cutoff = Instant.now().minus(Duration.ofDays(AiConstants.DEFAULT_CHAT_RETENTION_DAYS));
        int removed = chatMapper.deleteExpiredInactiveConversations(cutoff);
        if (removed > 0) {
            log.info("已自动清理超过 {} 天的非活动智能体对话 {} 个", AiConstants.DEFAULT_CHAT_RETENTION_DAYS, removed);
        }
    }

    private String buildChatSystemPrompt(String skillSnapshotJson, AiSettingEntity setting) {
        StringBuilder sb = new StringBuilder();
        sb.append("你是 X Sentinel 智能体文章创作助手。语言要求：").append(setting.getLanguage())
                .append("；语气风格：").append(setting.getTone()).append("。\n");
        List<?> skills = jsonComponent.fromJson(skillSnapshotJson, List.class);
        if (skills != null && !skills.isEmpty()) {
            sb.append("\n=== 用户关联的写作提示词与 Skills ===\n");
            for (Object item : skills) {
                if (item instanceof Map<?, ?> m) {
                    sb.append("【").append(m.get("name")).append("】：\n")
                            .append(m.get("instructions")).append("\n\n");
                }
            }
        }
        sb.append("\n请严格只输出一个 JSON 对象，格式如下：\n")
                .append("{\"reply\":\"对用户本轮指令的简明回复说明\",\"article\":{\"title\":\"文章标题\",\"excerpt\":\"摘要\",\"content\":\"完整文章正文\"}}\n")
                .append("若用户本轮仅在讨论大纲或澄清需求而尚未要求成文，可将 article 设为 null。");
        return sb.toString();
    }

    private String buildChatHistoryInput(List<AgentEntities.TurnEntity> allTurns, AgentEntities.TurnEntity currentTurn) {
        List<AgentEntities.TurnEntity> succeededPrev = allTurns.stream()
                .filter(t -> t.getSequence() < currentTurn.getSequence()
                        && AiJobStatusEnum.SUCCEEDED.getCode().equals(t.getStatus()))
                .toList();
        int startIdx = Math.max(0, succeededPrev.size() - AiConstants.MAX_CONTEXT_HISTORY_TURNS);
        StringBuilder sb = new StringBuilder();
        for (int i = startIdx; i < succeededPrev.size(); i++) {
            AgentEntities.TurnEntity prev = succeededPrev.get(i);
            sb.append("【历史第 ").append(prev.getSequence()).append(" 轮 - 用户】：\n").append(prev.getContent()).append("\n");
            sb.append("【历史第 ").append(prev.getSequence()).append(" 轮 - 助手回复】：\n").append(prev.getReply()).append("\n");
            if (prev.getArticle() != null) {
                sb.append("【历史第 ").append(prev.getSequence()).append(" 轮 - 文章版本】：\n").append(prev.getArticle()).append("\n");
            }
            sb.append("\n");
        }
        sb.append("【当前用户最新要求】：\n").append(currentTurn.getContent());
        return sb.toString();
    }

    private AgentEntities.ConversationEntity getRequiredOwnedConversation(Integer adminId, String conversationId) {
        AgentEntities.ConversationEntity conv = chatMapper.selectById(conversationId);
        if (conv == null || !adminId.equals(conv.getAdminId())) {
            throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "对话不存在或无访问权限");
        }
        return conv;
    }

    private AgentEntities.TurnEntity getRequiredTurnInConversation(String conversationId, String turnId) {
        AgentEntities.TurnEntity turn = chatMapper.selectTurnById(turnId);
        if (turn == null || !conversationId.equals(turn.getConversationId())) {
            throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "指定的对话消息不存在");
        }
        return turn;
    }

    private AiResponsesVO.AgentConversationVO toConversationVO(AgentEntities.ConversationEntity e) {
        return AiResponsesVO.AgentConversationVO.builder()
                .id(e.getId())
                .title(e.getTitle())
                .createdAt(e.getCreatedAt())
                .updatedAt(e.getUpdatedAt())
                .build();
    }

    private AiResponsesVO.AgentTurnVO toTurnVO(AgentEntities.TurnEntity t) {
        List<Map<String, Object>> snapList = t.getSkillSnapshot() != null
                ? jsonComponent.fromJson(t.getSkillSnapshot(), new TypeReference<List<Map<String, Object>>>() {
                })
                : Collections.emptyList();
        List<Map<String, Object>> trimmedSnap = snapList != null
                ? snapList.stream().map(m -> Map.of(
                        "id", m.get("id"),
                        "name", m.get("name"),
                        "content_type", m.getOrDefault("content_type", "prompt"),
                        "version", m.getOrDefault("version", 1)
                )).toList()
                : Collections.emptyList();

        return AiResponsesVO.AgentTurnVO.builder()
                .id(t.getId())
                .conversationId(t.getConversationId())
                .requestId(t.getRequestId())
                .sequence(t.getSequence())
                .content(t.getContent())
                .skillSnapshot(trimmedSnap)
                .status(t.getStatus())
                .attempts(t.getAttempts())
                .reply(t.getReply())
                .article(t.getArticle() != null ? jsonComponent.toMapOrEmpty(t.getArticle()) : null)
                .error(t.getError())
                .articleId(t.getArticleId() != null ? String.valueOf(t.getArticleId()) : null)
                .createdAt(t.getCreatedAt())
                .updatedAt(t.getUpdatedAt())
                .build();
    }
}
