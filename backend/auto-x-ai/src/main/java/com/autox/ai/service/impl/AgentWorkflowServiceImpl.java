package com.autox.ai.service.impl;

import com.autox.ai.components.AiModelProviderClient;
import com.autox.ai.constant.AiConstants;
import com.autox.ai.dto.AiRequestsDTO;
import com.autox.ai.entity.AgentEntities;
import com.autox.ai.entity.AiDraftEntity;
import com.autox.ai.enums.AiEnums.AgentNodeTypeEnum;
import com.autox.ai.enums.AiEnums.AiJobStatusEnum;
import com.autox.ai.enums.AiEnums.ArticlePublishStatusEnum;
import com.autox.ai.enums.AiEnums.ArticleSourceEnum;
import com.autox.ai.mapper.AgentWorkflowMapper;
import com.autox.ai.mapper.AiDraftArticleMapper;
import com.autox.ai.service.AgentWorkflowService;
import com.autox.ai.service.AiDataSourceService;
import com.autox.ai.vo.AiResponsesVO;
import com.autox.common.components.CredentialCipherComponent;
import com.autox.common.components.JsonComponent;
import com.autox.common.enums.ErrorCodeEnum;
import com.autox.common.exception.BusinessException;
import com.autox.common.vo.PaginatedVO;
import com.autox.poller.entity.MonitoredUserEntity;
import com.autox.poller.entity.TweetEntity;
import com.autox.poller.service.MonitoredUserService;
import com.autox.poller.service.TweetService;
import com.autox.skill.entity.AiSettingEntity;
import com.autox.skill.entity.AiSkillEntity;
import com.autox.skill.service.AiSkillService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Agent 节点定义、流程链编排与顺序上下文运行服务实现类
 *
 * 核心编排与恢复逻辑：
 * 1. 支持 custom（文本分析输出 text）、article（文章生成/修订输出 title/excerpt/content）、
 *    review（文章审核评分输出 score/decision/summary/issues/suggestions）三类强类型节点，单流程最多 10 步且允许重复引用同一节点；
 * 2. 运行启动时一次性冻结全部节点、关联 Skills 及来源素材（文章或推文）快照；
 * 3. 每步成功立即落库持久化，支持失败自动退避重试与管理员手动断点续跑（已完成步骤不重复消耗模型额度）。
 */
@Slf4j
@Service
public class AgentWorkflowServiceImpl implements AgentWorkflowService {

    private final AgentWorkflowMapper workflowMapper;
    private final AiDraftArticleMapper draftMapper;
    private final AiSkillService skillService;
    private final AiDataSourceService dataSourceService;
    private final TweetService tweetService;
    private final MonitoredUserService monitoredUserService;
    private final AiModelProviderClient modelProviderClient;
    private final CredentialCipherComponent cipherComponent;
    private final JsonComponent jsonComponent;

    public AgentWorkflowServiceImpl(AgentWorkflowMapper workflowMapper,
                                    AiDraftArticleMapper draftMapper,
                                    AiSkillService skillService,
                                    AiDataSourceService dataSourceService,
                                    TweetService tweetService,
                                    MonitoredUserService monitoredUserService,
                                    AiModelProviderClient modelProviderClient,
                                    CredentialCipherComponent cipherComponent,
                                    JsonComponent jsonComponent) {
        this.workflowMapper = workflowMapper;
        this.draftMapper = draftMapper;
        this.skillService = skillService;
        this.dataSourceService = dataSourceService;
        this.tweetService = tweetService;
        this.monitoredUserService = monitoredUserService;
        this.modelProviderClient = modelProviderClient;
        this.cipherComponent = cipherComponent;
        this.jsonComponent = jsonComponent;
    }

    @Override
    public PaginatedVO<AiResponsesVO.AgentNodeVO> listNodes(int page, int pageSize, Boolean active) {
        LambdaQueryWrapper<AgentEntities.NodeEntity> wrapper = new LambdaQueryWrapper<>();
        if (active != null) {
            wrapper.eq(AgentEntities.NodeEntity::getIsActive, active);
        }
        wrapper.orderByDesc(AgentEntities.NodeEntity::getUpdatedAt).orderByDesc(AgentEntities.NodeEntity::getId);
        Page<AgentEntities.NodeEntity> mpPage = workflowMapper.selectPage(new Page<>(page, pageSize), wrapper);
        List<AiResponsesVO.AgentNodeVO> items = mpPage.getRecords().stream().map(this::toNodeVO).toList();
        return PaginatedVO.of(items, mpPage.getTotal(), page, pageSize);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AiResponsesVO.AgentNodeVO createNode(AiRequestsDTO.AgentNodeSaveDTO request) {
        AgentNodeTypeEnum type = AgentNodeTypeEnum.fromCode(request.getNodeType());
        validateNodeSkills(request.getSkillIds());

        Instant now = Instant.now();
        AgentEntities.NodeEntity entity = new AgentEntities.NodeEntity();
        entity.setName(request.getName().trim());
        entity.setDescription(request.getDescription());
        entity.setNodeType(type.getCode());
        entity.setSkillIds(jsonComponent.toJson(request.getSkillIds().stream().filter(Objects::nonNull).distinct().toList()));
        entity.setIsActive(request.getIsActive() == null || request.getIsActive());
        entity.setVersion(1);
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        workflowMapper.insertNodeWithJson(entity);
        return toNodeVO(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AiResponsesVO.AgentNodeVO updateNode(Integer id, AiRequestsDTO.AgentNodeSaveDTO request) {
        AgentEntities.NodeEntity entity = getRequiredNode(id);
        if (request.getVersion() != null && !request.getVersion().equals(entity.getVersion())) {
            throw new BusinessException(ErrorCodeEnum.CONFLICT, "节点版本已变更，请刷新后重新编辑");
        }
        AgentNodeTypeEnum type = AgentNodeTypeEnum.fromCode(request.getNodeType());
        validateNodeSkills(request.getSkillIds());

        entity.setName(request.getName().trim());
        entity.setDescription(request.getDescription());
        entity.setNodeType(type.getCode());
        entity.setSkillIds(jsonComponent.toJson(request.getSkillIds().stream().filter(Objects::nonNull).distinct().toList()));
        entity.setIsActive(request.getIsActive() == null || request.getIsActive());
        entity.setVersion((entity.getVersion() == null ? 1 : entity.getVersion()) + 1);
        entity.setUpdatedAt(Instant.now());
        workflowMapper.updateNodeWithJson(entity);
        return toNodeVO(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void disableNode(Integer id) {
        AgentEntities.NodeEntity entity = getRequiredNode(id);
        entity.setIsActive(Boolean.FALSE);
        entity.setUpdatedAt(Instant.now());
        workflowMapper.updateNodeWithJson(entity);
    }

    @Override
    public PaginatedVO<AiResponsesVO.AgentWorkflowVO> listWorkflows(int page, int pageSize, Boolean active) {
        int offset = Math.max(0, (page - 1) * pageSize);
        List<AgentEntities.WorkflowEntity> rows = workflowMapper.selectWorkflowsPage(active, offset, pageSize);
        long total = workflowMapper.countWorkflows(active);
        return PaginatedVO.of(rows.stream().map(this::toWorkflowVO).toList(), total, page, pageSize);
    }

    @Override
    public AiResponsesVO.AgentWorkflowVO getWorkflow(Integer id) {
        return toWorkflowVO(getRequiredWorkflow(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AiResponsesVO.AgentWorkflowVO createWorkflow(AiRequestsDTO.AgentWorkflowSaveDTO request) {
        validateWorkflowNodeIds(request.getNodeIds());
        Instant now = Instant.now();
        AgentEntities.WorkflowEntity wf = new AgentEntities.WorkflowEntity();
        wf.setName(request.getName().trim());
        wf.setDescription(request.getDescription());
        wf.setIsActive(request.getIsActive() == null || request.getIsActive());
        wf.setVersion(1);
        wf.setCreatedAt(now);
        wf.setUpdatedAt(now);
        workflowMapper.insertWorkflow(wf);

        saveWorkflowSteps(wf.getId(), request.getNodeIds(), now);
        return toWorkflowVO(wf);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AiResponsesVO.AgentWorkflowVO updateWorkflow(Integer id, AiRequestsDTO.AgentWorkflowSaveDTO request) {
        AgentEntities.WorkflowEntity wf = getRequiredWorkflow(id);
        if (request.getVersion() != null && !request.getVersion().equals(wf.getVersion())) {
            throw new BusinessException(ErrorCodeEnum.CONFLICT, "流程版本已变更，请刷新后重试");
        }
        validateWorkflowNodeIds(request.getNodeIds());
        Instant now = Instant.now();
        wf.setName(request.getName().trim());
        wf.setDescription(request.getDescription());
        wf.setIsActive(request.getIsActive() == null || request.getIsActive());
        wf.setVersion((wf.getVersion() == null ? 1 : wf.getVersion()) + 1);
        wf.setUpdatedAt(now);
        workflowMapper.updateWorkflow(wf);

        saveWorkflowSteps(wf.getId(), request.getNodeIds(), now);
        return toWorkflowVO(wf);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void disableWorkflow(Integer id) {
        AgentEntities.WorkflowEntity wf = getRequiredWorkflow(id);
        wf.setIsActive(Boolean.FALSE);
        wf.setUpdatedAt(Instant.now());
        workflowMapper.updateWorkflow(wf);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AiResponsesVO.WorkflowRunVO createWorkflowRun(Integer adminId, AiRequestsDTO.AgentWorkflowRunCreateDTO request) {
        AiSettingEntity setting = skillService.getAiSettingEntity();
        if (!Boolean.TRUE.equals(setting.getEnabled())) {
            throw new BusinessException(ErrorCodeEnum.CONFLICT, "AI 创作功能尚未启用");
        }
        AiDataSourceService.ResolvedAiDataSource ds = dataSourceService.requireActiveDataSource();

        String reqHash = cipherComponent.sha256Hex(
                request.getWorkflowId() + ":" + request.getInputText() + ":" + request.getArticleId() + ":" + request.getTweetId()
        );
        AgentEntities.WorkflowRunEntity existing = workflowMapper.selectRunByAdminAndRequest(adminId, request.getRequestId().trim());
        if (existing != null) {
            if (!reqHash.equals(existing.getRequestHash())) {
                throw new BusinessException(ErrorCodeEnum.CONFLICT, "运行请求 ID 已被不同参数占用");
            }
            return toRunVO(existing);
        }

        AgentEntities.WorkflowEntity wf = getRequiredWorkflow(request.getWorkflowId());
        if (!Boolean.TRUE.equals(wf.getIsActive())) {
            throw new BusinessException(ErrorCodeEnum.CONFLICT, "该 Agent 流程已停用，无法启动新运行");
        }
        if (request.getWorkflowVersion() != null && !request.getWorkflowVersion().equals(wf.getVersion())) {
            throw new BusinessException(ErrorCodeEnum.CONFLICT, "流程配置已更新，请重新打开运行弹框");
        }

        List<Integer> nodeIds = workflowMapper.selectOrderedNodeIdsByWorkflow(wf.getId());
        if (nodeIds.isEmpty()) {
            throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "该流程尚未配置任何节点");
        }

        List<Map<String, Object>> stepSnapshots = new ArrayList<>();
        List<AgentEntities.NodeEntity> orderedNodes = new ArrayList<>();
        int pos = 1;
        for (Integer nid : nodeIds) {
            AgentEntities.NodeEntity node = getRequiredNode(nid);
            if (!Boolean.TRUE.equals(node.getIsActive())) {
                throw new BusinessException(ErrorCodeEnum.CONFLICT, "流程依赖的节点「" + node.getName() + "」已停用");
            }
            List<AiSkillEntity> skills = skillService.resolveActiveSkillsInOrder(
                    jsonComponent.toIntListOrEmpty(node.getSkillIds())
            );
            orderedNodes.add(node);

            Map<String, Object> stepSnap = new LinkedHashMap<>();
            stepSnap.put("position", pos++);
            stepSnap.put("node_id", node.getId());
            stepSnap.put("name", node.getName());
            stepSnap.put("node_type", node.getNodeType());
            stepSnap.put("version", node.getVersion());
            stepSnap.put("skills", skills.stream().map(skillService::toSkillVO).toList());
            stepSnapshots.add(stepSnap);
        }

        String sourceSnapshotJson = buildSourceSnapshotJson(request.getArticleId(), request.getTweetId());
        Instant now = Instant.now();
        String runId = UUID.randomUUID().toString();

        AgentEntities.WorkflowRunEntity run = new AgentEntities.WorkflowRunEntity();
        run.setId(runId);
        run.setAdminId(adminId);
        run.setRequestId(request.getRequestId().trim());
        run.setRequestHash(reqHash);
        run.setWorkflowId(wf.getId());
        run.setWorkflowName(wf.getName());
        run.setWorkflowVersion(wf.getVersion());
        run.setInputText(request.getInputText().trim());
        run.setSourceSnapshot(sourceSnapshotJson);
        run.setWorkflowSnapshot(jsonComponent.toJson(Map.of("steps", stepSnapshots)));
        run.setConfigSnapshot(jsonComponent.toJson(Map.of(
                "model", ds.model(),
                "data_source_name", ds.name(),
                "language", setting.getLanguage(),
                "tone", setting.getTone()
        )));
        run.setStatus(AiJobStatusEnum.QUEUED.getCode());
        run.setCurrentPosition(0);
        run.setNextAttemptAt(now);
        run.setCreatedAt(now);
        run.setUpdatedAt(now);
        workflowMapper.insertWorkflowRunWithJson(run);

        int stepPos = 1;
        for (AgentEntities.NodeEntity node : orderedNodes) {
            AgentEntities.WorkflowStepRunEntity stepRun = new AgentEntities.WorkflowStepRunEntity();
            stepRun.setRunId(runId);
            stepRun.setPosition(stepPos++);
            stepRun.setNodeName(node.getName());
            stepRun.setNodeType(node.getNodeType());
            stepRun.setStatus("pending");
            stepRun.setAttempts(0);
            workflowMapper.insertStepRunWithJson(stepRun);
        }
        return toRunVO(run);
    }

    @Override
    public PaginatedVO<AiResponsesVO.WorkflowRunVO> listWorkflowRuns(Integer adminId,
                                                                     int page,
                                                                     int pageSize,
                                                                     Integer workflowId,
                                                                     Long articleId) {
        int offset = Math.max(0, (page - 1) * pageSize);
        List<AgentEntities.WorkflowRunEntity> rows = workflowMapper.selectRunsPage(adminId, workflowId, articleId, offset, pageSize);
        long total = workflowMapper.countRuns(adminId, workflowId, articleId);
        return PaginatedVO.of(rows.stream().map(this::toRunVO).toList(), total, page, pageSize);
    }

    @Override
    public AiResponsesVO.WorkflowRunDetailVO getWorkflowRunDetail(Integer adminId, String runId) {
        AgentEntities.WorkflowRunEntity run = getRequiredOwnedRun(adminId, runId);
        List<AgentEntities.WorkflowStepRunEntity> stepRuns = workflowMapper.selectStepRunsByRunId(runId);
        Map<String, Object> sourceSnap = run.getSourceSnapshot() != null ? jsonComponent.toMapOrEmpty(run.getSourceSnapshot()) : null;

        boolean sourceChanged = false;
        if (sourceSnap != null && sourceSnap.get("article_id") instanceof Number aidNum
                && sourceSnap.get("revision") instanceof Number revNum) {
            AiDraftEntity currentArticle = draftMapper.selectById(aidNum.longValue());
            if (currentArticle == null || !Integer.valueOf(revNum.intValue()).equals(currentArticle.getRevision())) {
                sourceChanged = true;
            }
        }

        List<AiResponsesVO.WorkflowStepRunVO> stepVOs = stepRuns.stream().map(s ->
                AiResponsesVO.WorkflowStepRunVO.builder()
                        .position(s.getPosition())
                        .nodeName(s.getNodeName())
                        .nodeType(s.getNodeType())
                        .status(s.getStatus())
                        .attempts(s.getAttempts())
                        .output(s.getOutput() != null ? jsonComponent.toMapOrEmpty(s.getOutput()) : null)
                        .usage(s.getUsage() != null ? jsonComponent.toMapOrEmpty(s.getUsage()) : null)
                        .error(s.getError())
                        .startedAt(s.getStartedAt())
                        .completedAt(s.getCompletedAt())
                        .build()
        ).toList();

        return AiResponsesVO.WorkflowRunDetailVO.builder()
                .id(run.getId())
                .workflowId(run.getWorkflowId())
                .workflowName(run.getWorkflowName())
                .workflowVersion(run.getWorkflowVersion())
                .status(run.getStatus())
                .currentPosition(run.getCurrentPosition())
                .error(run.getError())
                .articleId(run.getArticleId())
                .inputText(run.getInputText())
                .sourceSnapshot(sourceSnap)
                .sourceChanged(sourceChanged)
                .workflowSnapshot(jsonComponent.toMapOrEmpty(run.getWorkflowSnapshot()))
                .configSnapshot(jsonComponent.toMapOrEmpty(run.getConfigSnapshot()))
                .steps(stepVOs)
                .createdAt(run.getCreatedAt())
                .updatedAt(run.getUpdatedAt())
                .completedAt(run.getCompletedAt())
                .build();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelWorkflowRun(Integer adminId, String runId) {
        AgentEntities.WorkflowRunEntity run = getRequiredOwnedRun(adminId, runId);
        if (AiJobStatusEnum.QUEUED.getCode().equals(run.getStatus())
                || AiJobStatusEnum.RUNNING.getCode().equals(run.getStatus())
                || AiJobStatusEnum.RETRY_WAIT.getCode().equals(run.getStatus())) {
            Instant now = Instant.now();
            run.setStatus(AiJobStatusEnum.CANCELLED.getCode());
            run.setClaimToken(null);
            run.setLeaseExpiresAt(null);
            run.setCompletedAt(now);
            run.setUpdatedAt(now);
            workflowMapper.updateWorkflowRunWithJson(run);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void retryWorkflowRun(Integer adminId, String runId) {
        AgentEntities.WorkflowRunEntity run = getRequiredOwnedRun(adminId, runId);
        if (!AiJobStatusEnum.FAILED.getCode().equals(run.getStatus())
                && !AiJobStatusEnum.CANCELLED.getCode().equals(run.getStatus())) {
            throw new BusinessException(ErrorCodeEnum.CONFLICT, "仅失败或已取消的流程运行支持重试");
        }
        Instant now = Instant.now();
        run.setStatus(AiJobStatusEnum.QUEUED.getCode());
        run.setError(null);
        run.setNextAttemptAt(now);
        run.setCompletedAt(null);
        run.setUpdatedAt(now);
        workflowMapper.updateWorkflowRunWithJson(run);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> saveRunArticleDraft(Integer adminId, String runId) {
        AgentEntities.WorkflowRunEntity run = getRequiredOwnedRun(adminId, runId);
        if (run.getArticleId() != null) {
            AiDraftEntity existing = draftMapper.selectById(run.getArticleId());
            if (existing != null) {
                return Map.of("article_id", existing.getId());
            }
        }
        List<AgentEntities.WorkflowStepRunEntity> stepRuns = workflowMapper.selectStepRunsByRunId(runId);
        AgentEntities.WorkflowStepRunEntity lastArticleStep = null;
        for (AgentEntities.WorkflowStepRunEntity sr : stepRuns) {
            if (AgentNodeTypeEnum.ARTICLE.getCode().equals(sr.getNodeType())
                    && AiJobStatusEnum.SUCCEEDED.getCode().equals(sr.getStatus())
                    && sr.getOutput() != null) {
                lastArticleStep = sr;
            }
        }
        if (lastArticleStep == null) {
            throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "该流程运行中不存在已成功输出的文章生成节点");
        }
        Map<String, Object> out = jsonComponent.toMapOrEmpty(lastArticleStep.getOutput());
        Instant now = Instant.now();
        AiDraftEntity draft = new AiDraftEntity();
        draft.setArticleSource(ArticleSourceEnum.AI.getCode());
        draft.setTitle(String.valueOf(out.getOrDefault("title", run.getWorkflowName())));
        draft.setContent(String.valueOf(out.getOrDefault("content", "")));
        draft.setExcerpt(out.get("excerpt") != null ? String.valueOf(out.get("excerpt")) : null);
        draft.setImages("[]");
        draft.setPublishStatus(ArticlePublishStatusEnum.UNPUBLISHED.getCode());
        draft.setMetadata(jsonComponent.toJson(Map.of(
                "workflow_run_id", run.getId(),
                "workflow_step", lastArticleStep.getPosition()
        )));
        draft.setRevision(1);
        draft.setCreatedAt(now);
        draft.setUpdatedAt(now);
        draftMapper.insertDraftWithJson(draft);

        run.setArticleId(draft.getId());
        run.setUpdatedAt(now);
        workflowMapper.updateWorkflowRunWithJson(run);
        return Map.of("article_id", draft.getId());
    }

    @Override
    @SuppressWarnings("unchecked")
    public boolean processNextDueWorkflowRun() {
        Instant now = Instant.now();
        String claimToken = UUID.randomUUID().toString();
        AgentEntities.WorkflowRunEntity run = workflowMapper.claimOneDueRun(now, now.plusSeconds(240), claimToken);
        if (run == null) {
            return false;
        }

        try {
            AiDataSourceService.ResolvedAiDataSource ds = dataSourceService.requireActiveDataSource();
            AiSettingEntity setting = skillService.getAiSettingEntity();
            Map<String, Object> wfSnap = jsonComponent.toMapOrEmpty(run.getWorkflowSnapshot());
            List<Map<String, Object>> snapSteps = wfSnap.get("steps") instanceof List<?> l
                    ? (List<Map<String, Object>>) l
                    : Collections.emptyList();
            List<AgentEntities.WorkflowStepRunEntity> stepRuns = workflowMapper.selectStepRunsByRunId(run.getId());

            List<Map<String, Object>> completedOutputs = new ArrayList<>();
            for (int idx = 0; idx < stepRuns.size(); idx++) {
                AgentEntities.WorkflowStepRunEntity stepRun = stepRuns.get(idx);
                if (AiJobStatusEnum.SUCCEEDED.getCode().equals(stepRun.getStatus())) {
                    completedOutputs.add(Map.of(
                            "position", stepRun.getPosition(),
                            "node_name", stepRun.getNodeName(),
                            "node_type", stepRun.getNodeType(),
                            "output", jsonComponent.toMapOrEmpty(stepRun.getOutput())
                    ));
                    continue;
                }

                // 检查运行期间是否被取消
                AgentEntities.WorkflowRunEntity latestRun = workflowMapper.selectRunById(run.getId());
                if (latestRun == null || !claimToken.equals(latestRun.getClaimToken())) {
                    return true;
                }

                latestRun.setCurrentPosition(stepRun.getPosition());
                latestRun.setUpdatedAt(Instant.now());
                workflowMapper.updateWorkflowRunWithJson(latestRun);

                stepRun.setStatus(AiJobStatusEnum.RUNNING.getCode());
                stepRun.setAttempts((stepRun.getAttempts() == null ? 0 : stepRun.getAttempts()) + 1);
                stepRun.setStartedAt(Instant.now());
                workflowMapper.updateStepRunWithJson(stepRun);

                Map<String, Object> stepSnap = idx < snapSteps.size() ? snapSteps.get(idx) : Collections.emptyMap();
                String sysPrompt = buildWorkflowStepSystemPrompt(stepRun.getNodeType(), stepSnap);
                String userPrompt = jsonComponent.toJson(Map.of(
                        "task", run.getInputText(),
                        "source", run.getSourceSnapshot() != null ? jsonComponent.toMapOrEmpty(run.getSourceSnapshot()) : Map.of(),
                        "previous_steps", completedOutputs
                ));

                try {
                    AiModelProviderClient.ModelJsonCompletionResult res = modelProviderClient.generateJsonObject(
                            AiModelProviderClient.ModelCompletionRequest.builder()
                                    .baseUrl(ds.baseUrl())
                                    .plainApiKey(ds.plainApiKey())
                                    .model(ds.model())
                                    .systemInstructions(sysPrompt)
                                    .userInput(userPrompt)
                                    .reasoningEffort(setting.getReasoningEffort())
                                    .maxOutputTokens(setting.getMaxOutputTokens())
                                    .timeoutSeconds(setting.getRequestTimeoutSeconds())
                                    .build()
                    );

                    Map<String, Object> normalizedOut = normalizeStepOutput(stepRun.getNodeType(), res.getParsedJson());
                    stepRun.setStatus(AiJobStatusEnum.SUCCEEDED.getCode());
                    stepRun.setOutput(jsonComponent.toJson(normalizedOut));
                    stepRun.setUsage(jsonComponent.toJson(Map.of(
                            "input_tokens", res.getInputTokens(),
                            "output_tokens", res.getOutputTokens()
                    )));
                    stepRun.setError(null);
                    stepRun.setCompletedAt(Instant.now());
                    workflowMapper.updateStepRunWithJson(stepRun);

                    completedOutputs.add(Map.of(
                            "position", stepRun.getPosition(),
                            "node_name", stepRun.getNodeName(),
                            "node_type", stepRun.getNodeType(),
                            "output", normalizedOut
                    ));
                } catch (Exception stepEx) {
                    int stepAttempts = stepRun.getAttempts();
                    stepRun.setError(truncateErr(stepEx.getMessage()));
                    if (stepAttempts >= 3) {
                        stepRun.setStatus(AiJobStatusEnum.FAILED.getCode());
                        stepRun.setCompletedAt(Instant.now());
                        workflowMapper.updateStepRunWithJson(stepRun);

                        latestRun.setStatus(AiJobStatusEnum.FAILED.getCode());
                        latestRun.setError("第 " + stepRun.getPosition() + " 步（" + stepRun.getNodeName() + "）执行失败: " + truncateErr(stepEx.getMessage()));
                        latestRun.setClaimToken(null);
                        latestRun.setLeaseExpiresAt(null);
                        latestRun.setCompletedAt(Instant.now());
                        latestRun.setUpdatedAt(Instant.now());
                        workflowMapper.updateWorkflowRunWithJson(latestRun);
                    } else {
                        stepRun.setStatus(AiJobStatusEnum.RETRY_WAIT.getCode());
                        workflowMapper.updateStepRunWithJson(stepRun);

                        latestRun.setStatus(AiJobStatusEnum.RETRY_WAIT.getCode());
                        latestRun.setClaimToken(null);
                        latestRun.setLeaseExpiresAt(null);
                        latestRun.setNextAttemptAt(Instant.now().plusSeconds(15L * stepAttempts));
                        latestRun.setUpdatedAt(Instant.now());
                        workflowMapper.updateWorkflowRunWithJson(latestRun);
                    }
                    return true;
                }
            }

            AgentEntities.WorkflowRunEntity finalRun = workflowMapper.selectRunById(run.getId());
            if (finalRun != null && claimToken.equals(finalRun.getClaimToken())) {
                Instant doneAt = Instant.now();
                finalRun.setStatus(AiJobStatusEnum.SUCCEEDED.getCode());
                finalRun.setClaimToken(null);
                finalRun.setLeaseExpiresAt(null);
                finalRun.setCompletedAt(doneAt);
                finalRun.setUpdatedAt(doneAt);
                workflowMapper.updateWorkflowRunWithJson(finalRun);
            }
        } catch (Exception ex) {
            AgentEntities.WorkflowRunEntity fresh = workflowMapper.selectRunById(run.getId());
            if (fresh != null && claimToken.equals(fresh.getClaimToken())) {
                fresh.setStatus(AiJobStatusEnum.FAILED.getCode());
                fresh.setError(truncateErr(ex.getMessage()));
                fresh.setClaimToken(null);
                fresh.setLeaseExpiresAt(null);
                fresh.setCompletedAt(Instant.now());
                fresh.setUpdatedAt(Instant.now());
                workflowMapper.updateWorkflowRunWithJson(fresh);
            }
        }
        return true;
    }

    private String buildWorkflowStepSystemPrompt(String nodeType, Map<String, Object> stepSnap) {
        StringBuilder sb = new StringBuilder();
        sb.append("你是 Agent 工作流中的专业处理节点「").append(stepSnap.getOrDefault("name", "")).append("」。\n");
        Object skillsObj = stepSnap.get("skills");
        if (skillsObj instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> m) {
                    sb.append("\n【节点关联指令 - ").append(m.get("name")).append("】：\n")
                            .append(m.get("instructions")).append("\n");
                }
            }
        }
        if (AgentNodeTypeEnum.ARTICLE.getCode().equals(nodeType)) {
            sb.append("\n请严格仅输出一个 JSON 对象：{\"title\":\"文章标题\",\"excerpt\":\"文章摘要\",\"content\":\"完整文章正文\"}");
        } else if (AgentNodeTypeEnum.REVIEW.getCode().equals(nodeType)) {
            sb.append("\n请严格仅输出一个 JSON 对象：{\"score\":85,\"decision\":\"pass|revise|reject\",\"summary\":\"审核总评\",\"issues\":[\"问题点\"],\"suggestions\":[\"改进建议\"]}");
        } else {
            sb.append("\n请严格仅输出一个 JSON 对象：{\"text\":\"完整分析或处理文本输出\"}");
        }
        return sb.toString();
    }

    private Map<String, Object> normalizeStepOutput(String nodeType, Map<String, Object> raw) {
        if (AgentNodeTypeEnum.ARTICLE.getCode().equals(nodeType)) {
            return Map.of(
                    "title", String.valueOf(raw.getOrDefault("title", "未命名文章")),
                    "excerpt", String.valueOf(raw.getOrDefault("excerpt", "")),
                    "content", String.valueOf(raw.getOrDefault("content", ""))
            );
        }
        if (AgentNodeTypeEnum.REVIEW.getCode().equals(nodeType)) {
            int score = raw.get("score") instanceof Number n ? Math.max(0, Math.min(100, n.intValue())) : 80;
            String dec = String.valueOf(raw.getOrDefault("decision", "pass"));
            if (!List.of("pass", "revise", "reject").contains(dec)) {
                dec = "pass";
            }
            return Map.of(
                    "score", score,
                    "decision", dec,
                    "summary", String.valueOf(raw.getOrDefault("summary", "")),
                    "issues", raw.get("issues") instanceof List<?> l ? l : List.of(),
                    "suggestions", raw.get("suggestions") instanceof List<?> l ? l : List.of()
            );
        }
        return Map.of("text", String.valueOf(raw.getOrDefault("text", jsonComponent.toJson(raw))));
    }

    private String buildSourceSnapshotJson(Long articleId, String tweetId) {
        if (articleId != null) {
            AiDraftEntity art = draftMapper.selectById(articleId);
            if (art == null) {
                throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "输入来源文章不存在");
            }
            return jsonComponent.toJson(Map.of(
                    "article_id", art.getId(),
                    "revision", art.getRevision(),
                    "title", art.getTitle(),
                    "excerpt", art.getExcerpt() != null ? art.getExcerpt() : "",
                    "content", art.getContent()
            ));
        }
        if (tweetId != null && !tweetId.isBlank()) {
            TweetEntity tw = tweetService.getRequiredEntityByTweetId(tweetId.trim());
            MonitoredUserEntity u = monitoredUserService.mapByIds(List.of(tw.getMonitoredUserId())).get(tw.getMonitoredUserId());
            return jsonComponent.toJson(Map.of(
                    "tweet_id", tw.getTweetId(),
                    "username", u != null ? u.getUsername() : "",
                    "posted_at", tw.getPostedAt().toString(),
                    "text", tw.getText()
            ));
        }
        return null;
    }

    private void validateNodeSkills(List<Integer> skillIds) {
        if (skillIds == null || skillIds.isEmpty()) {
            throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "每个 Agent 节点必须至少关联 1 项提示词或 Skill");
        }
        skillService.resolveActiveSkillsInOrder(skillIds);
    }

    private void validateWorkflowNodeIds(List<Integer> nodeIds) {
        if (nodeIds == null || nodeIds.isEmpty()) {
            throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "流程至少需要包含 1 个节点");
        }
        if (nodeIds.size() > AiConstants.MAX_WORKFLOW_STEPS) {
            throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "单个 Agent 流程最多支持 10 个步骤");
        }
        for (Integer nid : nodeIds) {
            getRequiredNode(nid);
        }
    }

    private void saveWorkflowSteps(Integer workflowId, List<Integer> orderedNodeIds, Instant now) {
        workflowMapper.deleteWorkflowSteps(workflowId);
        int pos = 1;
        for (Integer nid : orderedNodeIds) {
            AgentEntities.WorkflowStepEntity step = new AgentEntities.WorkflowStepEntity();
            step.setWorkflowId(workflowId);
            step.setNodeId(nid);
            step.setPosition(pos++);
            step.setCreatedAt(now);
            workflowMapper.insertWorkflowStep(step);
        }
    }

    private AgentEntities.NodeEntity getRequiredNode(Integer id) {
        AgentEntities.NodeEntity node = workflowMapper.selectById(id);
        if (node == null) {
            throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "Agent 节点不存在: id=" + id);
        }
        return node;
    }

    private AgentEntities.WorkflowEntity getRequiredWorkflow(Integer id) {
        AgentEntities.WorkflowEntity wf = workflowMapper.selectWorkflowById(id);
        if (wf == null) {
            throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "Agent 流程不存在: id=" + id);
        }
        return wf;
    }

    private AgentEntities.WorkflowRunEntity getRequiredOwnedRun(Integer adminId, String runId) {
        AgentEntities.WorkflowRunEntity run = workflowMapper.selectRunById(runId);
        if (run == null || !adminId.equals(run.getAdminId())) {
            throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "流程运行记录不存在");
        }
        return run;
    }

    private AiResponsesVO.AgentNodeVO toNodeVO(AgentEntities.NodeEntity e) {
        return AiResponsesVO.AgentNodeVO.builder()
                .id(e.getId())
                .name(e.getName())
                .description(e.getDescription())
                .nodeType(e.getNodeType())
                .skillIds(jsonComponent.toIntListOrEmpty(e.getSkillIds()))
                .isActive(e.getIsActive())
                .version(e.getVersion())
                .createdAt(e.getCreatedAt())
                .updatedAt(e.getUpdatedAt())
                .build();
    }

    private AiResponsesVO.AgentWorkflowVO toWorkflowVO(AgentEntities.WorkflowEntity wf) {
        List<Integer> nodeIds = workflowMapper.selectOrderedNodeIdsByWorkflow(wf.getId());
        Map<Integer, AgentEntities.NodeEntity> nodeMap = new HashMap<>();
        if (!nodeIds.isEmpty()) {
            for (AgentEntities.NodeEntity n : workflowMapper.selectBatchIds(nodeIds.stream().distinct().toList())) {
                nodeMap.put(n.getId(), n);
            }
        }
        List<AiResponsesVO.AgentNodeVO> orderedNodes = nodeIds.stream()
                .map(nodeMap::get)
                .filter(Objects::nonNull)
                .map(this::toNodeVO)
                .toList();
        return AiResponsesVO.AgentWorkflowVO.builder()
                .id(wf.getId())
                .name(wf.getName())
                .description(wf.getDescription())
                .nodeIds(nodeIds)
                .nodes(orderedNodes)
                .isActive(wf.getIsActive())
                .version(wf.getVersion())
                .createdAt(wf.getCreatedAt())
                .updatedAt(wf.getUpdatedAt())
                .build();
    }

    private AiResponsesVO.WorkflowRunVO toRunVO(AgentEntities.WorkflowRunEntity r) {
        return AiResponsesVO.WorkflowRunVO.builder()
                .id(r.getId())
                .workflowId(r.getWorkflowId())
                .workflowName(r.getWorkflowName())
                .workflowVersion(r.getWorkflowVersion())
                .status(r.getStatus())
                .currentPosition(r.getCurrentPosition())
                .error(r.getError())
                .articleId(r.getArticleId())
                .inputText(r.getInputText())
                .createdAt(r.getCreatedAt())
                .updatedAt(r.getUpdatedAt())
                .completedAt(r.getCompletedAt())
                .build();
    }

    private String truncateErr(String msg) {
        if (msg == null) {
            return "未知执行异常";
        }
        return msg.length() <= 480 ? msg : msg.substring(0, 480);
    }
}
