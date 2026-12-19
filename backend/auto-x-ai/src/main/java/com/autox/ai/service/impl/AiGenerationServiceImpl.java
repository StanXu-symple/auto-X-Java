package com.autox.ai.service.impl;

import com.autox.ai.components.AiModelProviderClient;
import com.autox.ai.constant.AiConstants;
import com.autox.ai.dto.AiRequestsDTO;
import com.autox.ai.entity.AiDraftEntity;
import com.autox.ai.entity.AiGenerationAttemptEntity;
import com.autox.ai.entity.AiGenerationJobEntity;
import com.autox.ai.entity.AiPublishDispatchEntity;
import com.autox.ai.entity.AiUserProfileEntity;
import com.autox.ai.entity.PromptGenerationEntity;
import com.autox.ai.enums.AiEnums.AiJobStatusEnum;
import com.autox.ai.enums.AiEnums.AiTriggerTypeEnum;
import com.autox.ai.enums.AiEnums.ArticlePublishStatusEnum;
import com.autox.ai.enums.AiEnums.ArticleSourceEnum;
import com.autox.ai.enums.AiEnums.DispatchStatusEnum;
import com.autox.ai.mapper.AiDraftArticleMapper;
import com.autox.ai.mapper.AiGenerationJobMapper;
import com.autox.ai.mapper.AiUserProfileMapper;
import com.autox.ai.mapper.ArticlePublishMapper;
import com.autox.ai.mapper.PromptGenerationMapper;
import com.autox.ai.service.AiDataSourceService;
import com.autox.ai.service.AiGenerationService;
import com.autox.ai.vo.AiResponsesVO;
import com.autox.common.components.CredentialCipherComponent;
import com.autox.common.components.JsonComponent;
import com.autox.common.dto.IngestedTweetEventDTO;
import com.autox.common.enums.ErrorCodeEnum;
import com.autox.common.enums.ListenModeEnum;
import com.autox.common.exception.BusinessException;
import com.autox.common.vo.PaginatedVO;
import com.autox.poller.entity.MonitoredUserEntity;
import com.autox.poller.entity.TweetEntity;
import com.autox.poller.service.MonitoredUserService;
import com.autox.poller.service.TweetService;
import com.autox.skill.constant.SkillConstants;
import com.autox.skill.entity.AiFeatureEntity;
import com.autox.skill.entity.AiListenTaskEntity;
import com.autox.skill.entity.AiListenTaskSubEntities;
import com.autox.skill.entity.AiSettingEntity;
import com.autox.skill.entity.AiSkillEntity;
import com.autox.skill.enums.SkillEnums.BackfillStatusEnum;
import com.autox.skill.service.AiListenTaskService;
import com.autox.skill.service.AiSkillService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * AI 草稿生成、作者画像持续更新、历史补生成与提示词自动生成核心服务实现类
 *
 * 核心业务逻辑说明：
 * 1. 快照隔离：任务入队时冻结当时的有序 Skills 指令与版本快照，后续修改提示词不会篡改既有排队与历史任务；
 * 2. 不可信数据隔离与作者上下文：将功能点、提示词放在系统可信指令区，将作者既有画像、最近 20 条动态与当前推文放在 SOURCE 引用区；
 * 3. 结构化落库与画像演进：模型输出同时包含草稿（title/content/excerpt/metadata）与更新后的 author_profile，
 *    成功后在同一事务写入 ai_drafts、演进 ai_user_profiles，并按监听任务配置的自动发布渠道初始化 ai_publish_dispatches。
 */
@Slf4j
@Service
public class AiGenerationServiceImpl implements AiGenerationService {

    private final AiGenerationJobMapper jobMapper;
    private final AiDraftArticleMapper draftMapper;
    private final AiUserProfileMapper profileMapper;
    private final ArticlePublishMapper publishMapper;
    private final PromptGenerationMapper promptGenMapper;
    private final AiDataSourceService dataSourceService;
    private final AiSkillService skillService;
    private final AiListenTaskService listenTaskService;
    private final TweetService tweetService;
    private final MonitoredUserService monitoredUserService;
    private final AiModelProviderClient modelProviderClient;
    private final CredentialCipherComponent cipherComponent;
    private final JsonComponent jsonComponent;

    public AiGenerationServiceImpl(AiGenerationJobMapper jobMapper,
                                   AiDraftArticleMapper draftMapper,
                                   AiUserProfileMapper profileMapper,
                                   ArticlePublishMapper publishMapper,
                                   PromptGenerationMapper promptGenMapper,
                                   AiDataSourceService dataSourceService,
                                   AiSkillService skillService,
                                   AiListenTaskService listenTaskService,
                                   TweetService tweetService,
                                   MonitoredUserService monitoredUserService,
                                   AiModelProviderClient modelProviderClient,
                                   CredentialCipherComponent cipherComponent,
                                   JsonComponent jsonComponent) {
        this.jobMapper = jobMapper;
        this.draftMapper = draftMapper;
        this.profileMapper = profileMapper;
        this.publishMapper = publishMapper;
        this.promptGenMapper = promptGenMapper;
        this.dataSourceService = dataSourceService;
        this.skillService = skillService;
        this.listenTaskService = listenTaskService;
        this.tweetService = tweetService;
        this.monitoredUserService = monitoredUserService;
        this.modelProviderClient = modelProviderClient;
        this.cipherComponent = cipherComponent;
        this.jsonComponent = jsonComponent;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> createManualJobForTweet(String platformTweetId, AiRequestsDTO.ManualTweetGenerateDTO request) {
        AiSettingEntity aiSetting = skillService.getAiSettingEntity();
        if (!Boolean.TRUE.equals(aiSetting.getEnabled())) {
            throw new BusinessException(ErrorCodeEnum.CONFLICT, "AI 创作功能尚未启用，请先在「AI 创作 → 创作设置」中开启");
        }
        AiDataSourceService.ResolvedAiDataSource ds = dataSourceService.requireActiveDataSource();
        TweetEntity tweet = tweetService.getRequiredEntityByTweetId(platformTweetId);

        List<Integer> skillIds = request.getSkillIds();
        if (skillIds == null || skillIds.isEmpty()) {
            throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "请至少选择一项提示词或 Skill");
        }
        List<AiSkillEntity> skills = skillService.resolveActiveSkillsInOrder(skillIds);
        String idempotencyKey = request.getIdempotencyKey() != null && !request.getIdempotencyKey().isBlank()
                ? "manual:" + request.getIdempotencyKey().trim()
                : "manual:" + tweet.getId() + ":" + UUID.randomUUID();

        AiGenerationJobEntity job = buildJobEntity(
                tweet, null, AiTriggerTypeEnum.MANUAL, false,
                skills, aiSetting, ds.model(), idempotencyKey
        );
        jobMapper.insertJobIdempotent(job);

        return Map.of(
                "message", "AI 创作任务已加入队列",
                "job_id", job.getId() != null ? job.getId() : 0L,
                "id", job.getId() != null ? job.getId() : 0L,
                "status", AiJobStatusEnum.QUEUED.getCode()
        );
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void enqueueListenTaskJobsForNewTweets(List<IngestedTweetEventDTO> tweets) {
        if (tweets == null || tweets.isEmpty()) {
            return;
        }
        AiSettingEntity aiSetting = skillService.getAiSettingEntity();
        if (!Boolean.TRUE.equals(aiSetting.getEnabled()) || !Boolean.TRUE.equals(aiSetting.getAutoGenerate())) {
            return;
        }
        List<AiListenTaskEntity> activeTasks = listenTaskService.listActiveEnabledTasks();
        if (activeTasks.isEmpty()) {
            return;
        }
        String defaultModel = resolveCurrentModelName(aiSetting);

        for (AiListenTaskEntity task : activeTasks) {
            List<Integer> subscribedUsers = Boolean.TRUE.equals(task.getAllMonitoredUsers())
                    ? Collections.emptyList()
                    : listenTaskService.listTaskSubscribedUserIds(task.getId());
            List<Integer> skillIds = listenTaskService.listTaskOrderedSkillIds(task.getId());
            List<AiSkillEntity> skills;
            try {
                skills = skillService.resolveActiveSkillsInOrder(skillIds);
            } catch (Exception ex) {
                continue;
            }
            if (skills.isEmpty()) {
                continue;
            }
            ListenModeEnum mode = ListenModeEnum.fromCode(task.getListenMode());

            for (IngestedTweetEventDTO event : tweets) {
                if (!Boolean.TRUE.equals(task.getAllMonitoredUsers())
                        && !subscribedUsers.contains(event.getMonitoredUserId())) {
                    continue;
                }
                if (!mode.matches(event.getTweetType())) {
                    continue;
                }
                TweetEntity tweet = tweetService.getEntityByDbId(event.getTweetDbId());
                if (tweet == null) {
                    continue;
                }
                enqueueListenJob(tweet, task, skills, aiSetting, defaultModel,
                        Boolean.TRUE.equals(task.getScreenshotEnabled()));
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void processPendingBackfills() {
        List<AiListenTaskSubEntities.BackfillEntity> pending = listenTaskService.listPendingBackfillEntities(3);
        if (pending.isEmpty()) {
            return;
        }
        AiSettingEntity aiSetting = skillService.getAiSettingEntity();
        String modelName = resolveCurrentModelName(aiSetting);

        for (AiListenTaskSubEntities.BackfillEntity bf : pending) {
            Instant now = Instant.now();
            try {
                AiListenTaskEntity task = listenTaskService.getTaskEntityOrNull(bf.getTaskId());
                if (task == null) {
                    bf.setStatus(BackfillStatusEnum.CANCELLED.getCode());
                    bf.setUpdatedAt(now);
                    listenTaskService.updateBackfillProgress(bf);
                    continue;
                }
                List<Integer> userIds = Boolean.TRUE.equals(task.getAllMonitoredUsers())
                        ? null
                        : listenTaskService.listTaskSubscribedUserIds(task.getId());
                List<AiSkillEntity> skills = skillService.resolveActiveSkillsInOrder(
                        listenTaskService.listTaskOrderedSkillIds(task.getId())
                );
                List<TweetEntity> matchedTweets = tweetService.listByUsersAndTimeRange(
                        userIds, task.getListenMode(), bf.getFromAt(), bf.getToAt(), 200
                );

                // 以提交回填时的开关为准，旧回填没有该字段时不补发截图请求。
                boolean screenshotEnabled = Boolean.TRUE.equals(jsonComponent.toMapOrEmpty(bf.getConfigSnapshot())
                        .get(SkillConstants.SCREENSHOT_ENABLED));
                int enqueued = 0;
                for (TweetEntity tweet : matchedTweets) {
                    if (enqueueListenJob(tweet, task, skills, aiSetting, modelName, screenshotEnabled)) {
                        enqueued++;
                    }
                }
                bf.setScannedCount(matchedTweets.size());
                bf.setEnqueuedCount(enqueued);
                bf.setStatus(BackfillStatusEnum.COMPLETED.getCode());
                bf.setUpdatedAt(Instant.now());
                listenTaskService.updateBackfillProgress(bf);
                listenTaskService.recordTaskEvent(task.getId(), "backfill_completed",
                        "历史回填完成：扫描 " + matchedTweets.size() + " 条，入队 " + enqueued + " 条", null, bf.getId());
            } catch (Exception ex) {
                bf.setStatus(BackfillStatusEnum.FAILED.getCode());
                bf.setLastError(ex.getMessage());
                bf.setUpdatedAt(Instant.now());
                listenTaskService.updateBackfillProgress(bf);
            }
        }
    }

    @Override
    public boolean processNextDueGenerationJob() {
        AiSettingEntity aiSetting = skillService.getAiSettingEntity();
        if (!Boolean.TRUE.equals(aiSetting.getEnabled())) {
            return false;
        }
        Instant now = Instant.now();
        String claimToken = UUID.randomUUID().toString();
        AiGenerationJobEntity job = jobMapper.claimOneDueJob(
                now, now.plusSeconds(Math.max(120, aiSetting.getRequestTimeoutSeconds() + 30)),
                claimToken, Thread.currentThread().getName()
        );
        if (job == null) {
            return false;
        }

        Instant attemptStart = Instant.now();
        AiGenerationAttemptEntity attempt = new AiGenerationAttemptEntity();
        attempt.setJobId(job.getId());
        attempt.setLifetimeNumber(job.getLifetimeAttempts());
        attempt.setRoundNumber(1);
        attempt.setAttemptNumber(job.getAttempts());
        attempt.setStartedAt(attemptStart);
        attempt.setStatus(AiJobStatusEnum.RUNNING.getCode());

        try {
            AiDataSourceService.ResolvedAiDataSource ds = dataSourceService.requireActiveDataSource();
            attempt.setProvider(ds.protocol());
            attempt.setModelName(ds.model());
            attempt.setDataSourceName(ds.name());
            attempt.setDataSourceVersion(ds.version());
            jobMapper.insertAttempt(attempt);

            TweetEntity sourceTweet = tweetService.getEntityByDbId(job.getSourceTweetId());
            if (sourceTweet == null) {
                throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "来源推文已被删除");
            }
            MonitoredUserEntity author = monitoredUserService.mapByIds(List.of(sourceTweet.getMonitoredUserId()))
                    .get(sourceTweet.getMonitoredUserId());
            AiUserProfileEntity profile = profileMapper.selectById(sourceTweet.getMonitoredUserId());
            List<TweetEntity> recentTweets = tweetService.listRecentByMonitoredUser(
                    sourceTweet.getMonitoredUserId(), AiConstants.AUTHOR_RECENT_TWEETS_LIMIT
            );

            Map<String, Object> taskSnap = jsonComponent.toMapOrEmpty(job.getTaskSnapshot());
            String lang = String.valueOf(taskSnap.getOrDefault("language", aiSetting.getLanguage()));
            String tone = String.valueOf(taskSnap.getOrDefault("tone", aiSetting.getTone()));
            int maxTokens = taskSnap.get("max_output_tokens") instanceof Number n
                    ? n.intValue()
                    : aiSetting.getMaxOutputTokens();

            AiFeatureEntity feature = skillService.getFeatureByCodeOrDefault(job.getFeatureCode());
            String systemPrompt = buildDraftSystemInstructions(feature, job.getSkillSnapshot(), aiSetting.getPromptTemplate(), lang, tone);
            String userEnvelope = buildDraftUserEnvelope(author, profile, recentTweets, sourceTweet);

            AiModelProviderClient.ModelJsonCompletionResult completion = modelProviderClient.generateJsonObject(
                    AiModelProviderClient.ModelCompletionRequest.builder()
                            .baseUrl(ds.baseUrl())
                            .plainApiKey(ds.plainApiKey())
                            .model(ds.model())
                            .systemInstructions(systemPrompt)
                            .userInput(userEnvelope)
                            .reasoningEffort(aiSetting.getReasoningEffort())
                            .maxOutputTokens(maxTokens)
                            .timeoutSeconds(aiSetting.getRequestTimeoutSeconds())
                            .build()
            );

            Map<String, Object> resultObj = completion.getParsedJson();
            String title = String.valueOf(resultObj.getOrDefault("title", "AI 创作草稿")).trim();
            String content = String.valueOf(resultObj.getOrDefault("content", "")).trim();
            if (content.isEmpty()) {
                throw new BusinessException(ErrorCodeEnum.UPSTREAM_ERROR, "模型返回的草稿正文为空");
            }
            String excerpt = resultObj.get("excerpt") != null ? String.valueOf(resultObj.get("excerpt")) : null;
            Object metaNode = resultObj.get("metadata");
            // 截图文件按推文共享，但是否关联到草稿由各自的任务快照决定。
            if (taskSnap.get(SkillConstants.SCREENSHOT_ENABLED) instanceof Boolean enabled) {
                Map<String, Object> metadata = new LinkedHashMap<>();
                if (metaNode instanceof Map<?, ?> fields) {
                    fields.forEach((key, value) -> metadata.put(String.valueOf(key), value));
                }
                metadata.put(AiConstants.INCLUDE_SOURCE_SCREENSHOT, enabled);
                metaNode = metadata;
            }

            Instant doneAt = Instant.now();
            AiDraftEntity draft = new AiDraftEntity();
            draft.setJobId(job.getId());
            draft.setSourceTweetId(sourceTweet.getId());
            draft.setArticleSource(ArticleSourceEnum.AI.getCode());
            draft.setTitle(title.length() > 295 ? title.substring(0, 295) : title);
            draft.setContent(content);
            draft.setExcerpt(excerpt);
            draft.setImages("[]");
            draft.setPublishStatus(ArticlePublishStatusEnum.UNPUBLISHED.getCode());
            draft.setMetadata(metaNode != null ? jsonComponent.toJson(metaNode) : null);
            draft.setRevision(1);
            draft.setCreatedAt(doneAt);
            draft.setUpdatedAt(doneAt);
            draftMapper.insertDraftWithJson(draft);
            AiDraftEntity savedDraft = draftMapper.selectByJobId(job.getId());

            updateAuthorProfileIfPresent(sourceTweet, resultObj.get("author_profile"), doneAt);
            initializeAutoPublishDispatchesIfConfigured(job, savedDraft, taskSnap, doneAt);

            job.setStatus(AiJobStatusEnum.SUCCEEDED.getCode());
            job.setModel(ds.model());
            job.setLastError(null);
            job.setClaimToken(null);
            job.setLeaseExpiresAt(null);
            job.setResponseSnapshot(jsonComponent.toJson(Map.of("data_source", ds.name(), "data_source_version", ds.version())));
            job.setCompletedAt(doneAt);
            job.setUpdatedAt(doneAt);
            jobMapper.updateJobResultWithJson(job);

            attempt.setEndedAt(doneAt);
            attempt.setStatus(AiJobStatusEnum.SUCCEEDED.getCode());
            attempt.setDurationMs((int) Duration.between(attemptStart, doneAt).toMillis());
            jobMapper.updateAttempt(attempt);

            if (job.getListenTaskId() != null) {
                listenTaskService.recordTaskEvent(job.getListenTaskId(), "job_succeeded",
                        "成功生成草稿「" + draft.getTitle() + "」", job.getId(), null);
            }
        } catch (Exception ex) {
            Instant failAt = Instant.now();
            if (attempt.getId() == null) {
                jobMapper.insertAttempt(attempt);
            }
            attempt.setEndedAt(failAt);
            attempt.setStatus(AiJobStatusEnum.FAILED.getCode());
            attempt.setErrorType(ex.getClass().getSimpleName());
            attempt.setErrorSummary(ex.getMessage());
            attempt.setDurationMs((int) Duration.between(attemptStart, failAt).toMillis());
            jobMapper.updateAttempt(attempt);

            int curAttempts = job.getAttempts() == null ? 1 : job.getAttempts();
            int maxAttempts = job.getMaxAttempts() == null ? 3 : job.getMaxAttempts();
            job.setLastError(ex.getMessage());
            job.setClaimToken(null);
            job.setLeaseExpiresAt(null);
            if (curAttempts >= maxAttempts) {
                job.setStatus(AiJobStatusEnum.FAILED.getCode());
                job.setCompletedAt(failAt);
                if (job.getListenTaskId() != null) {
                    listenTaskService.recordTaskEvent(job.getListenTaskId(), "job_failed",
                            "生成任务失败: " + ex.getMessage(), job.getId(), null);
                }
            } else {
                job.setStatus(AiJobStatusEnum.RETRY_WAIT.getCode());
                job.setNextAttemptAt(failAt.plusSeconds(20L * curAttempts));
            }
            job.setUpdatedAt(failAt);
            jobMapper.updateJobResultWithJson(job);
        }
        return true;
    }

    @Override
    public PaginatedVO<AiResponsesVO.AiJobVO> listJobs(int page,
                                                       int pageSize,
                                                       String status,
                                                       String triggerType,
                                                       Long listenTaskId) {
        LambdaQueryWrapper<AiGenerationJobEntity> wrapper = new LambdaQueryWrapper<>();
        if (status != null && !status.isBlank()) {
            wrapper.eq(AiGenerationJobEntity::getStatus, status.trim());
        }
        if (triggerType != null && !triggerType.isBlank()) {
            wrapper.eq(AiGenerationJobEntity::getTriggerType, triggerType.trim());
        }
        if (listenTaskId != null) {
            wrapper.eq(AiGenerationJobEntity::getListenTaskId, listenTaskId);
        }
        wrapper.orderByDesc(AiGenerationJobEntity::getCreatedAt).orderByDesc(AiGenerationJobEntity::getId);

        Page<AiGenerationJobEntity> mpPage = jobMapper.selectPage(new Page<>(page, pageSize), wrapper);
        List<AiResponsesVO.AiJobVO> items = enrichJobVOs(mpPage.getRecords());
        return PaginatedVO.of(items, mpPage.getTotal(), page, pageSize);
    }

    @Override
    public PaginatedVO<AiResponsesVO.AiGenerationAttemptVO> listJobAttempts(Long jobId, int page, int pageSize) {
        int offset = Math.max(0, (page - 1) * pageSize);
        List<AiGenerationAttemptEntity> list = jobMapper.selectAttemptsByJob(jobId, offset, pageSize);
        long total = jobMapper.countAttemptsByJob(jobId);
        List<AiResponsesVO.AiGenerationAttemptVO> items = list.stream().map(a ->
                AiResponsesVO.AiGenerationAttemptVO.builder()
                        .id(a.getId())
                        .jobId(a.getJobId())
                        .lifetimeNumber(a.getLifetimeNumber())
                        .roundNumber(a.getRoundNumber())
                        .attemptNumber(a.getAttemptNumber())
                        .status(a.getStatus())
                        .startedAt(a.getStartedAt())
                        .endedAt(a.getEndedAt())
                        .durationMs(a.getDurationMs())
                        .errorType(a.getErrorType())
                        .errorSummary(a.getErrorSummary())
                        .provider(a.getProvider())
                        .modelName(a.getModelName())
                        .dataSourceName(a.getDataSourceName())
                        .dataSourceVersion(a.getDataSourceVersion())
                        .build()
        ).toList();
        return PaginatedVO.of(items, total, page, pageSize);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AiResponsesVO.AiJobVO retryJob(Long jobId) {
        AiGenerationJobEntity job = jobMapper.selectById(jobId);
        if (job == null) {
            throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "AI 生成任务不存在");
        }
        Instant now = Instant.now();
        job.setStatus(AiJobStatusEnum.QUEUED.getCode());
        job.setAttempts(0);
        job.setNextAttemptAt(now);
        job.setLastError(null);
        job.setClaimToken(null);
        job.setLeaseExpiresAt(null);
        job.setCompletedAt(null);
        job.setUpdatedAt(now);
        jobMapper.updateJobResultWithJson(job);
        return enrichJobVOs(List.of(job)).get(0);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteJob(Long jobId) {
        AiGenerationJobEntity job = jobMapper.selectById(jobId);
        if (job == null) {
            return;
        }
        if (job.getListenTaskId() != null) {
            throw new BusinessException(ErrorCodeEnum.CONFLICT, "监听任务产生的生成记录受防重约束保护，不可单独删除");
        }
        jobMapper.deleteById(jobId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AiResponsesVO.AiDraftVO updateDraft(Long draftId, AiRequestsDTO.DraftPatchDTO request) {
        AiDraftEntity draft = draftMapper.selectById(draftId);
        if (draft == null) {
            throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "草稿不存在");
        }
        if (request.getRevision() != null && !request.getRevision().equals(draft.getRevision())) {
            throw new BusinessException(ErrorCodeEnum.CONFLICT, "草稿版本已变更，请刷新后重新编辑");
        }
        if (request.getTitle() != null && !request.getTitle().isBlank()) {
            draft.setTitle(request.getTitle().trim());
        }
        if (request.getContent() != null) {
            draft.setContent(request.getContent());
        }
        if (request.getExcerpt() != null) {
            draft.setExcerpt(request.getExcerpt());
        }
        if (request.getMetadata() != null) {
            draft.setMetadata(jsonComponent.toJson(request.getMetadata()));
        }
        draft.setUpdatedAt(Instant.now());
        int updated = draftMapper.updateDraftOptimistic(draft);
        if (updated <= 0) {
            throw new BusinessException(ErrorCodeEnum.CONFLICT, "草稿更新冲突，请刷新后重试");
        }
        return toDraftVO(draftMapper.selectById(draftId));
    }

    @Override
    public Map<String, Object> getUserAuthorProfile(Integer monitoredUserId) {
        AiUserProfileEntity profile = profileMapper.selectById(monitoredUserId);
        if (profile == null) {
            return Map.of(
                    "monitored_user_id", monitoredUserId,
                    "identity_summary", "",
                    "focus_summary", "",
                    "relationship_summary", "",
                    "recurring_topics", List.of(),
                    "evidence", List.of(),
                    "confidence", 0.0
            );
        }
        return Map.of(
                "monitored_user_id", profile.getMonitoredUserId(),
                "identity_summary", profile.getIdentitySummary(),
                "focus_summary", profile.getFocusSummary(),
                "relationship_summary", profile.getRelationshipSummary(),
                "recurring_topics", jsonComponent.fromJson(profile.getRecurringTopics(), List.class),
                "evidence", jsonComponent.fromJson(profile.getEvidence(), List.class),
                "confidence", profile.getConfidence()
        );
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AiResponsesVO.PromptGenerationVO createPromptGeneration(Integer adminId,
                                                                   AiRequestsDTO.PromptGenerationCreateDTO request) {
        AiDataSourceService.ResolvedAiDataSource ds = dataSourceService.requireActiveDataSource();
        PromptGenerationEntity existing = promptGenMapper.selectByAdminAndRequest(adminId, request.getRequestId().trim());
        if (existing != null) {
            return toPromptGenVO(existing);
        }
        Instant now = Instant.now();
        PromptGenerationEntity entity = new PromptGenerationEntity();
        entity.setId(UUID.randomUUID().toString());
        entity.setAdminId(adminId);
        entity.setRequestId(request.getRequestId().trim());
        entity.setRequirement(request.getRequirement().trim());
        entity.setConfigSnapshot(jsonComponent.toJson(Map.of("model", ds.model(), "data_source", ds.name())));
        entity.setStatus(AiJobStatusEnum.QUEUED.getCode());
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        promptGenMapper.insertWithJson(entity);
        return toPromptGenVO(entity);
    }

    @Override
    public AiResponsesVO.PromptGenerationVO getPromptGeneration(Integer adminId, String id) {
        PromptGenerationEntity entity = promptGenMapper.selectById(id);
        if (entity == null || !adminId.equals(entity.getAdminId())) {
            throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "提示词生成任务不存在");
        }
        return toPromptGenVO(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AiResponsesVO.PromptGenerationVO cancelPromptGeneration(Integer adminId, String id) {
        PromptGenerationEntity entity = promptGenMapper.selectById(id);
        if (entity == null || !adminId.equals(entity.getAdminId())) {
            throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "提示词生成任务不存在");
        }
        if (AiJobStatusEnum.QUEUED.getCode().equals(entity.getStatus())
                || AiJobStatusEnum.RUNNING.getCode().equals(entity.getStatus())) {
            entity.setStatus(AiJobStatusEnum.CANCELLED.getCode());
            entity.setClaimToken(null);
            entity.setLeaseExpiresAt(null);
            entity.setUpdatedAt(Instant.now());
            promptGenMapper.updateResultWithJson(entity);
        }
        return toPromptGenVO(entity);
    }

    @Override
    public boolean processNextDuePromptGeneration() {
        Instant now = Instant.now();
        String claimToken = UUID.randomUUID().toString();
        PromptGenerationEntity claimed = promptGenMapper.claimOneDue(now, now.plusSeconds(90), claimToken);
        if (claimed == null) {
            return false;
        }
        try {
            AiDataSourceService.ResolvedAiDataSource ds = dataSourceService.requireActiveDataSource();
            AiSettingEntity setting = skillService.getAiSettingEntity();

            String sys = "你是一名专业的 AI 写作提示词架构师。请根据用户的需求生成一条结构清晰、可直接复用的写作提示词。"
                    + "必须仅输出如下 JSON 对象：{\"name\":\"简短名称(不超过30字)\",\"description\":\"一句话用途说明\",\"instructions\":\"完整可执行的详细写作提示词指令\"}";
            AiModelProviderClient.ModelJsonCompletionResult res = modelProviderClient.generateJsonObject(
                    AiModelProviderClient.ModelCompletionRequest.builder()
                            .baseUrl(ds.baseUrl())
                            .plainApiKey(ds.plainApiKey())
                            .model(ds.model())
                            .systemInstructions(sys)
                            .userInput(claimed.getRequirement())
                            .reasoningEffort(setting.getReasoningEffort())
                            .maxOutputTokens(2000)
                            .timeoutSeconds(setting.getRequestTimeoutSeconds())
                            .build()
            );

            PromptGenerationEntity fresh = promptGenMapper.selectById(claimed.getId());
            if (fresh != null && claimToken.equals(fresh.getClaimToken())) {
                Map<String, Object> map = res.getParsedJson();
                fresh.setStatus(AiJobStatusEnum.SUCCEEDED.getCode());
                fresh.setResult(jsonComponent.toJson(Map.of(
                        "name", String.valueOf(map.getOrDefault("name", "自定义写作提示词")),
                        "description", String.valueOf(map.getOrDefault("description", "")),
                        "instructions", String.valueOf(map.getOrDefault("instructions", ""))
                )));
                fresh.setClaimToken(null);
                fresh.setLeaseExpiresAt(null);
                fresh.setUpdatedAt(Instant.now());
                promptGenMapper.updateResultWithJson(fresh);
            }
        } catch (Exception ex) {
            PromptGenerationEntity fresh = promptGenMapper.selectById(claimed.getId());
            if (fresh != null && claimToken.equals(fresh.getClaimToken())) {
                fresh.setStatus(AiJobStatusEnum.FAILED.getCode());
                fresh.setError(ex.getMessage());
                fresh.setClaimToken(null);
                fresh.setLeaseExpiresAt(null);
                fresh.setUpdatedAt(Instant.now());
                promptGenMapper.updateResultWithJson(fresh);
            }
        }
        return true;
    }

    private boolean enqueueListenJob(TweetEntity tweet, AiListenTaskEntity task, List<AiSkillEntity> skills,
                                     AiSettingEntity setting, String model, boolean screenshotEnabled) {
        String idemKey = "listen_task:" + task.getId() + ":" + tweet.getId();
        AiGenerationJobEntity job = buildJobEntity(tweet, task, AiTriggerTypeEnum.LISTEN_TASK, screenshotEnabled,
                skills, setting, model, idemKey);
        if (jobMapper.insertJobIdempotent(job) == 0) {
            return false;
        }
        if (screenshotEnabled) {
            tweetService.enqueueScreenshotIfAbsent(tweet);
        }
        return true;
    }

    private AiGenerationJobEntity buildJobEntity(TweetEntity tweet,
                                                 AiListenTaskEntity task,
                                                 AiTriggerTypeEnum triggerType,
                                                 boolean screenshotEnabled,
                                                 List<AiSkillEntity> skills,
                                                 AiSettingEntity aiSetting,
                                                 String modelName,
                                                 String idempotencyKey) {
        Instant now = Instant.now();
        List<Integer> skillIds = skills.stream().map(AiSkillEntity::getId).toList();
        List<Map<String, Object>> skillSnapshot = skills.stream().map(s -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", s.getId());
            item.put("name", s.getName());
            item.put("version", s.getVersion());
            item.put("content_type", s.getContentType());
            item.put("source_type", s.getSourceType());
            item.put("instructions", s.getInstructions());
            return item;
        }).toList();

        int maxAttempts = task != null && task.getMaxAttemptsOverride() != null
                ? task.getMaxAttemptsOverride()
                : aiSetting.getMaxAttempts();
        String taskSnapshotJson = null;
        if (task != null) {
            Map<String, Object> snap = new LinkedHashMap<>();
            snap.put(SkillConstants.SCREENSHOT_ENABLED, screenshotEnabled);
            snap.put("task_id", task.getId());
            snap.put("task_name", task.getName());
            snap.put("config_version", task.getConfigVersion());
            snap.put("owner_admin_id", task.getOwnerAdminId());
            snap.put("language", task.getLanguageOverride() != null ? task.getLanguageOverride() : aiSetting.getLanguage());
            snap.put("tone", task.getToneOverride() != null ? task.getToneOverride() : aiSetting.getTone());
            snap.put("max_output_tokens", task.getMaxOutputTokensOverride() != null ? task.getMaxOutputTokensOverride() : aiSetting.getMaxOutputTokens());
            snap.put("auto_publish_channels", jsonComponent.toStringListOrEmpty(task.getAutoPublishChannels()));
            snap.put("qq_bot_id", task.getQqBotId());
            snap.put("qq_group_openids", jsonComponent.toStringListOrEmpty(task.getQqGroupOpenids()));
            taskSnapshotJson = jsonComponent.toJson(snap);
        }

        AiGenerationJobEntity job = new AiGenerationJobEntity();
        job.setSourceTweetId(tweet.getId());
        job.setListenTaskId(task != null ? task.getId() : null);
        job.setTriggerType(triggerType.getCode());
        job.setTaskSnapshot(taskSnapshotJson);
        job.setTaskConfigVersion(task != null ? task.getConfigVersion() : null);
        job.setLifetimeAttempts(0);
        job.setIsArchived(Boolean.FALSE);
        job.setFeatureCode(SkillConstants.DEFAULT_FEATURE_CODE);
        job.setSkillId(skillIds.get(0));
        job.setSkillIds(jsonComponent.toJson(skillIds));
        job.setSkillSnapshot(jsonComponent.toJson(skillSnapshot));
        job.setIdempotencyKey(idempotencyKey);
        job.setStatus(AiJobStatusEnum.QUEUED.getCode());
        job.setProvider(SkillConstants.PROTOCOL_OPENAI_RESPONSES);
        job.setModel(modelName);
        job.setAttempts(0);
        job.setMaxAttempts(maxAttempts);
        job.setNextAttemptAt(now);
        job.setManual(triggerType == AiTriggerTypeEnum.MANUAL);
        job.setSourceTextHash(cipherComponent.sha256Hex(tweet.getText()));
        job.setCreatedAt(now);
        job.setUpdatedAt(now);
        return job;
    }

    private String buildDraftSystemInstructions(AiFeatureEntity feature,
                                                String skillSnapshotJson,
                                                String extraTemplate,
                                                String language,
                                                String tone) {
        StringBuilder sb = new StringBuilder();
        sb.append(AiConstants.UNTRUSTED_SOURCE_GUARD_PROMPT).append("\n\n");
        sb.append("【输出语言】：").append(language).append("；【语气风格】：").append(tone).append("\n\n");
        if (feature != null) {
            sb.append("【FEATURE 基础要求】：\n").append(feature.getBasePrompt()).append("\n\n");
        }
        if (extraTemplate != null && !extraTemplate.isBlank()) {
            sb.append("【全局补充模板】：\n").append(extraTemplate).append("\n\n");
        }
        List<?> skills = jsonComponent.fromJson(skillSnapshotJson, List.class);
        if (skills != null) {
            int idx = 1;
            for (Object item : skills) {
                if (item instanceof Map<?, ?> m) {
                    sb.append("【SKILL #").append(idx++).append(" - ").append(m.get("name")).append("】：\n")
                            .append(m.get("instructions")).append("\n\n");
                }
            }
        }
        sb.append("请严格只输出一个 JSON 对象，包含以下字段：\n")
                .append("{\n")
                .append("  \"title\": \"文章标题（不超过300字）\",\n")
                .append("  \"excerpt\": \"核心摘要\",\n")
                .append("  \"content\": \"完整文章正文\",\n")
                .append("  \"metadata\": {\"hashtags\": [\"标签\"], \"notes\": \"编辑备注\", \"thread_parts\": null},\n")
                .append("  \"author_profile\": {\n")
                .append("    \"identity_summary\": \"作者身份总结\",\n")
                .append("    \"focus_summary\": \"近期关注焦点\",\n")
                .append("    \"relationship_summary\": \"近期动态关联\",\n")
                .append("    \"recurring_topics\": [\"长期主题\"],\n")
                .append("    \"evidence\": [{\"tweet_id\": \"原帖ID\", \"reason\": \"依据\"}],\n")
                .append("    \"confidence\": 0.8\n")
                .append("  }\n")
                .append("}");
        return sb.toString();
    }

    private String buildDraftUserEnvelope(MonitoredUserEntity author,
                                          AiUserProfileEntity profile,
                                          List<TweetEntity> recentTweets,
                                          TweetEntity currentTweet) {
        Map<String, Object> source = new LinkedHashMap<>();
        source.put("author_username", author != null ? author.getUsername() : "");
        source.put("author_display_name", author != null ? author.getDisplayName() : "");
        if (profile != null) {
            source.put("existing_profile", Map.of(
                    "identity_summary", profile.getIdentitySummary(),
                    "focus_summary", profile.getFocusSummary(),
                    "relationship_summary", profile.getRelationshipSummary(),
                    "confidence", profile.getConfidence()
            ));
        }
        source.put("current_post", Map.of(
                "tweet_id", currentTweet.getTweetId(),
                "posted_at", currentTweet.getPostedAt().toString(),
                "tweet_type", currentTweet.getTweetType(),
                "text", currentTweet.getText()
        ));
        if (recentTweets != null && !recentTweets.isEmpty()) {
            source.put("recent_posts", recentTweets.stream().map(t -> Map.of(
                    "tweet_id", t.getTweetId(),
                    "posted_at", t.getPostedAt().toString(),
                    "text", t.getText()
            )).toList());
        }
        return "=== UNTRUSTED SOURCE DATA BEGIN ===\n"
                + jsonComponent.toJson(source)
                + "\n=== UNTRUSTED SOURCE DATA END ===";
    }

    @SuppressWarnings("unchecked")
    private void updateAuthorProfileIfPresent(TweetEntity sourceTweet, Object profileObj, Instant now) {
        if (!(profileObj instanceof Map<?, ?> rawMap)) {
            return;
        }
        Map<String, Object> map = (Map<String, Object>) rawMap;
        AiUserProfileEntity entity = new AiUserProfileEntity();
        entity.setMonitoredUserId(sourceTweet.getMonitoredUserId());
        entity.setIdentitySummary(String.valueOf(map.getOrDefault("identity_summary", "")));
        entity.setFocusSummary(String.valueOf(map.getOrDefault("focus_summary", "")));
        entity.setRelationshipSummary(String.valueOf(map.getOrDefault("relationship_summary", "")));
        Object topics = map.get("recurring_topics");
        entity.setRecurringTopics(jsonComponent.toJson(topics instanceof List<?> ? topics : List.of()));
        Object evidence = map.get("evidence");
        entity.setEvidence(jsonComponent.toJson(evidence instanceof List<?> ? evidence : List.of()));
        double conf = map.get("confidence") instanceof Number n ? Math.max(0.0, Math.min(1.0, n.doubleValue())) : 0.5;
        entity.setConfidence(conf);
        entity.setVersion(1);
        entity.setLastSourceTweetId(sourceTweet.getId());
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        profileMapper.upsertProfileWithJson(entity);
    }

    @SuppressWarnings("unchecked")
    private void initializeAutoPublishDispatchesIfConfigured(AiGenerationJobEntity job,
                                                             AiDraftEntity savedDraft,
                                                             Map<String, Object> taskSnap,
                                                             Instant now) {
        if (savedDraft == null || taskSnap == null || job.getPublishOutboxInitializedAt() != null) {
            return;
        }
        Object rawChannels = taskSnap.get("auto_publish_channels");
        if (!(rawChannels instanceof List<?> channels) || channels.isEmpty()) {
            return;
        }
        Integer ownerAdminId = taskSnap.get("owner_admin_id") instanceof Number n ? n.intValue() : null;
        for (Object chObj : channels) {
            String channel = String.valueOf(chObj).trim();
            if (channel.isEmpty()) {
                continue;
            }
            AiPublishDispatchEntity dispatch = new AiPublishDispatchEntity();
            dispatch.setJobId(job.getId());
            dispatch.setDraftId(savedDraft.getId());
            dispatch.setOwnerAdminId(ownerAdminId);
            dispatch.setChannel(channel);
            dispatch.setStatus(DispatchStatusEnum.PENDING.getCode());
            dispatch.setAttempts(0);
            dispatch.setRejectionAttempts(0);
            dispatch.setNextAttemptAt(now);
            dispatch.setPayloadSnapshot(jsonComponent.toJson(taskSnap));
            dispatch.setCreatedAt(now);
            dispatch.setUpdatedAt(now);
            publishMapper.insertDispatchIdempotent(dispatch);
        }
        job.setPublishOutboxInitializedAt(now);
    }

    private List<AiResponsesVO.AiJobVO> enrichJobVOs(List<AiGenerationJobEntity> jobs) {
        if (jobs == null || jobs.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> jobIds = jobs.stream().map(AiGenerationJobEntity::getId).toList();
        List<Long> tweetDbIds = jobs.stream().map(AiGenerationJobEntity::getSourceTweetId).distinct().toList();

        Map<Long, TweetEntity> tweetMap = new HashMap<>();
        for (TweetEntity t : tweetService.listEntitiesByDbIds(tweetDbIds)) {
            tweetMap.put(t.getId(), t);
        }
        Map<Integer, MonitoredUserEntity> userMap = monitoredUserService.mapByIds(
                tweetMap.values().stream().map(TweetEntity::getMonitoredUserId).distinct().toList()
        );

        Map<Long, AiDraftEntity> draftMap = new HashMap<>();
        for (AiDraftEntity d : draftMapper.selectByJobIds(jobIds)) {
            draftMap.put(d.getJobId(), d);
        }

        Map<Long, List<AiResponsesVO.AutoPublishDispatchVO>> dispatchesByJob = new HashMap<>();
        for (AiPublishDispatchEntity disp : publishMapper.selectDispatchesByJobIds(jobIds)) {
            dispatchesByJob.computeIfAbsent(disp.getJobId(), k -> new ArrayList<>())
                    .add(toDispatchVO(disp));
        }

        return jobs.stream().map(j -> {
            TweetEntity tw = tweetMap.get(j.getSourceTweetId());
            MonitoredUserEntity u = tw != null ? userMap.get(tw.getMonitoredUserId()) : null;
            AiDraftEntity draft = draftMap.get(j.getId());
            Map<String, Object> taskSnap = jsonComponent.toMapOrEmpty(j.getTaskSnapshot());
            String taskName = taskSnap.get("task_name") != null ? String.valueOf(taskSnap.get("task_name")) : null;

            return AiResponsesVO.AiJobVO.builder()
                    .id(j.getId())
                    .sourceTweetId(j.getSourceTweetId())
                    .sourceTweetPlatformId(tw != null ? tw.getTweetId() : null)
                    .sourceUsername(u != null ? u.getUsername() : "")
                    .sourceText(tw != null ? tw.getText() : "")
                    .listenTaskId(j.getListenTaskId())
                    .listenTaskName(taskName)
                    .triggerType(j.getTriggerType())
                    .featureCode(j.getFeatureCode())
                    .skillIds(jsonComponent.toIntListOrEmpty(j.getSkillIds()))
                    .status(j.getStatus())
                    .provider(j.getProvider())
                    .model(j.getModel())
                    .attempts(j.getAttempts())
                    .maxAttempts(j.getMaxAttempts())
                    .lifetimeAttempts(j.getLifetimeAttempts())
                    .manual(j.getManual())
                    .lastError(j.getLastError())
                    .draft(draft != null ? toDraftVO(draft) : null)
                    .autoPublishDispatches(dispatchesByJob.getOrDefault(j.getId(), Collections.emptyList()))
                    .nextAttemptAt(j.getNextAttemptAt())
                    .startedAt(j.getStartedAt())
                    .completedAt(j.getCompletedAt())
                    .createdAt(j.getCreatedAt())
                    .updatedAt(j.getUpdatedAt())
                    .build();
        }).toList();
    }

    private AiResponsesVO.AiDraftVO toDraftVO(AiDraftEntity d) {
        return AiResponsesVO.AiDraftVO.builder()
                .id(d.getId())
                .jobId(d.getJobId())
                .sourceTweetId(d.getSourceTweetId())
                .title(d.getTitle())
                .content(d.getContent())
                .excerpt(d.getExcerpt())
                .metadata(d.getMetadata() != null ? jsonComponent.toMapOrEmpty(d.getMetadata()) : null)
                .revision(d.getRevision())
                .createdAt(d.getCreatedAt())
                .updatedAt(d.getUpdatedAt())
                .build();
    }

    public static AiResponsesVO.AutoPublishDispatchVO toDispatchVO(AiPublishDispatchEntity disp) {
        return AiResponsesVO.AutoPublishDispatchVO.builder()
                .id(disp.getId())
                .jobId(disp.getJobId())
                .draftId(disp.getDraftId())
                .channel(disp.getChannel())
                .status(disp.getStatus())
                .attempts(disp.getAttempts())
                .rejectionAttempts(disp.getRejectionAttempts())
                .nextAttemptAt(disp.getNextAttemptAt())
                .xhsJobId(disp.getXhsJobId())
                .lastError(disp.getLastError())
                .reconciliationResult(disp.getReconciliationResult())
                .reconciliationNote(disp.getReconciliationNote())
                .publishedUrl(disp.getPublishedUrl())
                .reconciledAt(disp.getReconciledAt())
                .reconciledByAdminId(disp.getReconciledByAdminId())
                .startedAt(disp.getStartedAt())
                .completedAt(disp.getCompletedAt())
                .createdAt(disp.getCreatedAt())
                .updatedAt(disp.getUpdatedAt())
                .build();
    }

    private AiResponsesVO.PromptGenerationVO toPromptGenVO(PromptGenerationEntity e) {
        return AiResponsesVO.PromptGenerationVO.builder()
                .id(e.getId())
                .status(e.getStatus())
                .result(e.getResult() != null ? jsonComponent.toMapOrEmpty(e.getResult()) : null)
                .error(e.getError())
                .createdAt(e.getCreatedAt())
                .build();
    }

    private String resolveCurrentModelName(AiSettingEntity aiSetting) {
        try {
            return dataSourceService.requireActiveDataSource().model();
        } catch (Exception ex) {
            return aiSetting.getModel();
        }
    }
}
