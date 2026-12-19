package com.autox.skill.service.impl;

import com.autox.common.components.JsonComponent;
import com.autox.common.enums.ErrorCodeEnum;
import com.autox.common.enums.ListenModeEnum;
import com.autox.common.exception.BusinessException;
import com.autox.common.vo.PaginatedVO;
import com.autox.poller.entity.MonitoredUserEntity;
import com.autox.poller.entity.TweetEntity;
import com.autox.poller.service.MonitoredUserService;
import com.autox.poller.service.TweetService;
import com.autox.qq.entity.QqBotAccountEntity;
import com.autox.qq.service.QqChannelService;
import com.autox.skill.components.ListenTaskJobPort;
import com.autox.skill.constant.SkillConstants;
import com.autox.skill.dto.SkillRequestsDTO;
import com.autox.skill.entity.AiListenTaskEntity;
import com.autox.skill.entity.AiListenTaskSubEntities;
import com.autox.skill.entity.AiSkillEntity;
import com.autox.skill.enums.SkillEnums.BackfillStatusEnum;
import com.autox.skill.enums.SkillEnums.ListenTaskStateEnum;
import com.autox.skill.enums.SkillEnums.QueueDecisionEnum;
import com.autox.skill.mapper.AiListenTaskMapper;
import com.autox.skill.service.AiListenTaskService;
import com.autox.skill.service.AiSkillService;
import com.autox.skill.vo.SkillResponsesVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * AI 监听任务管理服务实现类
 *
 * 核心设计说明：
 * 1. 乐观锁版本控制（config_version）：修改监听任务配置时校验客户端传入的 configVersion，成功后递增版本号；
 * 2. 旧快照队列挂起决策：当任务修改了关联的 Skills 或输出配置，且数据库仍存在旧版本排队中的生成任务时，
 *    自动将 queueHoldReason 置为 awaiting_queue_decision，交由管理员明确选择继续执行旧快照还是取消旧队列；
 * 3. 历史回填请求冻结：创建任务附带 initialSyncDays > 0 或手动发起回填时，写入 ai_listen_task_backfills 供后台异步分批入队。
 */
@Service
public class AiListenTaskServiceImpl implements AiListenTaskService {

    private final AiListenTaskMapper taskMapper;
    private final AiSkillService skillService;
    private final MonitoredUserService monitoredUserService;
    private final TweetService tweetService;
    private final QqChannelService qqChannelService;
    private final List<ListenTaskJobPort> jobPorts;
    private final JsonComponent jsonComponent;

    public AiListenTaskServiceImpl(AiListenTaskMapper taskMapper,
                                   AiSkillService skillService,
                                   MonitoredUserService monitoredUserService,
                                   TweetService tweetService,
                                   QqChannelService qqChannelService,
                                   List<ListenTaskJobPort> jobPorts,
                                   JsonComponent jsonComponent) {
        this.taskMapper = taskMapper;
        this.skillService = skillService;
        this.monitoredUserService = monitoredUserService;
        this.tweetService = tweetService;
        this.qqChannelService = qqChannelService;
        this.jobPorts = jobPorts != null ? jobPorts : Collections.emptyList();
        this.jsonComponent = jsonComponent;
    }

    @Override
    public SkillResponsesVO.ListenTaskPageVO listListenTasks(int page,
                                                             int pageSize,
                                                             String query,
                                                             String state,
                                                             Integer monitoredUserId,
                                                             Boolean includeArchived) {
        LambdaQueryWrapper<AiListenTaskEntity> wrapper = new LambdaQueryWrapper<>();
        if (state != null && !state.isBlank()) {
            wrapper.eq(AiListenTaskEntity::getDesiredState, state.trim());
        } else if (!Boolean.TRUE.equals(includeArchived)) {
            wrapper.ne(AiListenTaskEntity::getDesiredState, ListenTaskStateEnum.ARCHIVED.getCode());
        }
        if (query != null && !query.isBlank()) {
            wrapper.like(AiListenTaskEntity::getName, query.trim());
        }
        if (monitoredUserId != null) {
            wrapper.and(w -> w.eq(AiListenTaskEntity::getAllMonitoredUsers, Boolean.TRUE)
                    .or()
                    .inSql(AiListenTaskEntity::getId,
                            "SELECT task_id FROM ai_listen_task_subscriptions WHERE monitored_user_id = " + monitoredUserId));
        }
        wrapper.orderByDesc(AiListenTaskEntity::getUpdatedAt).orderByDesc(AiListenTaskEntity::getId);

        Page<AiListenTaskEntity> mpPage = taskMapper.selectPage(new Page<>(page, pageSize), wrapper);
        List<SkillResponsesVO.ListenTaskVO> items = mpPage.getRecords().stream().map(this::toTaskVO).toList();
        SkillResponsesVO.ListenTaskStatsVO summary = queryStatsOrZero(null);
        return SkillResponsesVO.ListenTaskPageVO.of(PaginatedVO.of(items, mpPage.getTotal(), page, pageSize), summary);
    }

    @Override
    public SkillResponsesVO.ListenTaskVO getListenTaskDetail(Long id) {
        return toTaskVO(getRequiredTask(id));
    }

    @Override
    public AiListenTaskEntity getTaskEntityOrNull(Long id) {
        return id == null ? null : taskMapper.selectById(id);
    }

    @Override
    public List<AiListenTaskEntity> listActiveEnabledTasks() {
        return taskMapper.selectList(new LambdaQueryWrapper<AiListenTaskEntity>()
                .eq(AiListenTaskEntity::getDesiredState, ListenTaskStateEnum.ENABLED.getCode())
                .isNull(AiListenTaskEntity::getQueueHoldReason));
    }

    @Override
    public List<Integer> listTaskSubscribedUserIds(Long taskId) {
        return taskMapper.selectSubscribedUserIds(taskId);
    }

    @Override
    public List<Integer> listTaskOrderedSkillIds(Long taskId) {
        return taskMapper.selectOrderedSkillIds(taskId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SkillResponsesVO.ListenTaskVO createListenTask(Integer ownerAdminId, SkillRequestsDTO.ListenTaskSaveDTO request) {
        List<AiSkillEntity> skills = validateAndResolveTaskSkills(request.getSkillIds());
        validatePublishChannels(request.getAutoPublishChannels(), request.getQqBotId(), request.getQqGroupOpenids());
        if (!Boolean.TRUE.equals(request.getAllMonitoredUsers())
                && (request.getMonitoredUserIds() == null || request.getMonitoredUserIds().isEmpty())) {
            throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "请至少选择一个监听账号或开启监听全部账号");
        }

        Instant now = Instant.now();
        String desiredState = ListenTaskStateEnum.ENABLED.getCode().equalsIgnoreCase(request.getDesiredState())
                ? ListenTaskStateEnum.ENABLED.getCode()
                : ListenTaskStateEnum.PAUSED.getCode();
        int syncDays = request.getInitialSyncDays() != null && request.getInitialSyncDays() > 0
                ? Math.min(request.getInitialSyncDays(), 90)
                : 0;

        AiListenTaskEntity entity = new AiListenTaskEntity();
        entity.setOwnerAdminId(ownerAdminId);
        entity.setName(request.getName().trim());
        entity.setDesiredState(desiredState);
        entity.setAllMonitoredUsers(Boolean.TRUE.equals(request.getAllMonitoredUsers()));
        entity.setListenMode(ListenModeEnum.fromCode(request.getListenMode()).getCode());
        entity.setAutoPublishChannels(jsonComponent.toJson(
                request.getAutoPublishChannels() != null ? request.getAutoPublishChannels() : Collections.emptyList()
        ));
        if (request.getScreenshotEnabled() != null || entity.getScreenshotEnabled() == null) {
            entity.setScreenshotEnabled(Boolean.TRUE.equals(request.getScreenshotEnabled()));
        }
        entity.setQqBotId(request.getQqBotId());
        entity.setQqGroupOpenids(jsonComponent.toJson(
                request.getQqGroupOpenids() != null ? request.getQqGroupOpenids() : Collections.emptyList()
        ));
        entity.setFeatureCode(SkillConstants.DEFAULT_FEATURE_CODE);
        entity.setConfigVersion(1);
        if (ListenTaskStateEnum.ENABLED.getCode().equals(desiredState)) {
            entity.setActivatedAt(now);
            entity.setEffectiveFrom(now);
        }
        entity.setInitialSyncDays(syncDays);
        if (syncDays > 0) {
            entity.setInitialBackfillFrom(now.minus(Duration.ofDays(syncDays)));
            entity.setInitialBackfillTo(now);
        }
        entity.setMaxAttemptsOverride(request.getMaxAttemptsOverride());
        entity.setLanguageOverride(request.getLanguageOverride());
        entity.setToneOverride(request.getToneOverride());
        entity.setMaxOutputTokensOverride(request.getMaxOutputTokensOverride());
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        taskMapper.insertTaskWithJson(entity);

        syncSubscriptionsAndSkills(entity.getId(), request.getMonitoredUserIds(), skills, now);
        recordTaskEvent(entity.getId(), "task_created", "创建监听任务「" + entity.getName() + "」", null, null);

        if (syncDays > 0 && ListenTaskStateEnum.ENABLED.getCode().equals(desiredState)) {
            enqueueBackfillInternal(entity, entity.getInitialBackfillFrom(), now, "init-" + entity.getId(), true);
        }
        return toTaskVO(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SkillResponsesVO.ListenTaskVO updateListenTask(Long id, SkillRequestsDTO.ListenTaskSaveDTO request) {
        AiListenTaskEntity entity = getRequiredTask(id);
        if (ListenTaskStateEnum.ARCHIVED.getCode().equals(entity.getDesiredState())) {
            throw new BusinessException(ErrorCodeEnum.CONFLICT, "已归档的监听任务不可编辑");
        }
        if (request.getConfigVersion() != null && !request.getConfigVersion().equals(entity.getConfigVersion())) {
            throw new BusinessException(ErrorCodeEnum.CONFLICT, "监听任务已被其他操作修改，请刷新后重试");
        }

        List<AiSkillEntity> skills = validateAndResolveTaskSkills(request.getSkillIds());
        validatePublishChannels(request.getAutoPublishChannels(), request.getQqBotId(), request.getQqGroupOpenids());

        Instant now = Instant.now();
        int newVersion = (entity.getConfigVersion() == null ? 1 : entity.getConfigVersion()) + 1;
        entity.setName(request.getName().trim());
        entity.setAllMonitoredUsers(Boolean.TRUE.equals(request.getAllMonitoredUsers()));
        entity.setListenMode(ListenModeEnum.fromCode(request.getListenMode()).getCode());
        entity.setAutoPublishChannels(jsonComponent.toJson(
                request.getAutoPublishChannels() != null ? request.getAutoPublishChannels() : Collections.emptyList()
        ));
        if (request.getScreenshotEnabled() != null || entity.getScreenshotEnabled() == null) {
            entity.setScreenshotEnabled(Boolean.TRUE.equals(request.getScreenshotEnabled()));
        }
        entity.setQqBotId(request.getQqBotId());
        entity.setQqGroupOpenids(jsonComponent.toJson(
                request.getQqGroupOpenids() != null ? request.getQqGroupOpenids() : Collections.emptyList()
        ));
        entity.setConfigVersion(newVersion);
        entity.setMaxAttemptsOverride(request.getMaxAttemptsOverride());
        entity.setLanguageOverride(request.getLanguageOverride());
        entity.setToneOverride(request.getToneOverride());
        entity.setMaxOutputTokensOverride(request.getMaxOutputTokensOverride());
        entity.setUpdatedAt(now);

        long oldQueuedCount = countPendingOldJobs(entity.getId(), newVersion);
        if (oldQueuedCount > 0) {
            entity.setQueueHoldReason(SkillConstants.HOLD_REASON_AWAITING_QUEUE_DECISION);
        }

        taskMapper.updateTaskWithJson(entity);
        syncSubscriptionsAndSkills(entity.getId(), request.getMonitoredUserIds(), skills, now);
        recordTaskEvent(entity.getId(), "task_updated", "更新配置至版本 v" + newVersion, null, null);
        return toTaskVO(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SkillResponsesVO.ListenTaskVO pauseListenTask(Long id) {
        AiListenTaskEntity entity = getRequiredTask(id);
        entity.setDesiredState(ListenTaskStateEnum.PAUSED.getCode());
        entity.setUpdatedAt(Instant.now());
        taskMapper.updateTaskWithJson(entity);
        recordTaskEvent(id, "task_paused", "暂停监听任务", null, null);
        return toTaskVO(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SkillResponsesVO.ListenTaskVO resumeListenTask(Long id) {
        AiListenTaskEntity entity = getRequiredTask(id);
        Instant now = Instant.now();
        entity.setDesiredState(ListenTaskStateEnum.ENABLED.getCode());
        if (entity.getActivatedAt() == null) {
            entity.setActivatedAt(now);
        }
        entity.setEffectiveFrom(now);
        entity.setUpdatedAt(now);
        taskMapper.updateTaskWithJson(entity);
        recordTaskEvent(id, "task_resumed", "恢复启用监听任务", null, null);
        return toTaskVO(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SkillResponsesVO.ListenTaskVO archiveListenTask(Long id) {
        AiListenTaskEntity entity = getRequiredTask(id);
        Instant now = Instant.now();
        entity.setDesiredState(ListenTaskStateEnum.ARCHIVED.getCode());
        entity.setArchivedAt(now);
        entity.setQueueHoldReason(null);
        entity.setUpdatedAt(now);
        taskMapper.updateTaskWithJson(entity);
        recordTaskEvent(id, "task_archived", "归档监听任务", null, null);
        return toTaskVO(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SkillResponsesVO.ListenTaskVO applyQueueDecision(Long id, SkillRequestsDTO.QueueDecisionRequestDTO request) {
        AiListenTaskEntity entity = getRequiredTask(id);
        QueueDecisionEnum decision = QueueDecisionEnum.fromCode(request.getDecision());
        int cancelled = 0;
        if (decision == QueueDecisionEnum.CANCEL_OLD_QUEUE && !jobPorts.isEmpty()) {
            cancelled = jobPorts.get(0).cancelPendingOldSnapshotJobs(id, entity.getConfigVersion());
        }
        entity.setQueueHoldReason(null);
        entity.setUpdatedAt(Instant.now());
        taskMapper.updateTaskWithJson(entity);
        recordTaskEvent(id, "queue_decision",
                decision == QueueDecisionEnum.CANCEL_OLD_QUEUE
                        ? "已取消旧配置排队任务 " + cancelled + " 条"
                        : "确认继续按旧快照执行排队任务",
                null, null);
        return toTaskVO(entity);
    }

    @Override
    public SkillResponsesVO.ListenTaskPreviewResultVO previewListenTask(SkillRequestsDTO.ListenTaskPreviewDTO request) {
        Instant toAt = request.getToAt() != null && !request.getToAt().isBlank()
                ? Instant.parse(request.getToAt().trim())
                : Instant.now();
        int days = request.getInitialSyncDays() != null && request.getInitialSyncDays() > 0
                ? request.getInitialSyncDays()
                : 7;
        Instant fromAt = request.getFromAt() != null && !request.getFromAt().isBlank()
                ? Instant.parse(request.getFromAt().trim())
                : toAt.minus(Duration.ofDays(days));

        List<MonitoredUserEntity> allUsers = monitoredUserService.listAllActiveOrPausedEntities();
        List<Integer> targetUserIds;
        List<Map<String, Object>> unavailable = new ArrayList<>();

        if (Boolean.TRUE.equals(request.getAllMonitoredUsers())) {
            targetUserIds = allUsers.stream().map(MonitoredUserEntity::getId).toList();
            for (MonitoredUserEntity u : allUsers) {
                if (!Boolean.TRUE.equals(u.getIsActive())) {
                    unavailable.add(Map.of("id", u.getId(), "username", u.getUsername(), "reason", "账号已暂停"));
                }
            }
        } else {
            targetUserIds = request.getMonitoredUserIds() != null ? request.getMonitoredUserIds() : Collections.emptyList();
            Map<Integer, MonitoredUserEntity> userMap = monitoredUserService.mapByIds(targetUserIds);
            for (Integer uid : targetUserIds) {
                MonitoredUserEntity u = userMap.get(uid);
                if (u == null) {
                    unavailable.add(Map.of("id", uid, "username", String.valueOf(uid), "reason", "账号不存在"));
                } else if (!Boolean.TRUE.equals(u.getIsActive())) {
                    unavailable.add(Map.of("id", u.getId(), "username", u.getUsername(), "reason", "账号已暂停"));
                }
            }
        }

        List<TweetEntity> matchedTweets = targetUserIds.isEmpty()
                ? Collections.emptyList()
                : tweetService.listByUsersAndTimeRange(targetUserIds, request.getListenMode(), fromAt, toAt, 500);
        long matched = matchedTweets.size();
        long duplicates = 0;
        if (request.getTaskId() != null && !matchedTweets.isEmpty() && !jobPorts.isEmpty()) {
            List<Long> tweetIds = matchedTweets.stream().map(TweetEntity::getId).toList();
            duplicates = jobPorts.get(0).countExistingJobsForTaskAndTweets(request.getTaskId(), tweetIds);
        }
        long pending = Math.max(0L, matched - duplicates);

        return SkillResponsesVO.ListenTaskPreviewResultVO.builder()
                .matched(matched)
                .duplicates(duplicates)
                .legacyGenerated(0L)
                .pending(pending)
                .unavailableAccounts(unavailable)
                .build();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SkillResponsesVO.BackfillVO createBackfill(Long taskId, SkillRequestsDTO.BackfillCreateDTO request) {
        AiListenTaskEntity task = getRequiredTask(taskId);
        Instant fromAt = Instant.parse(request.getFromAt().trim());
        Instant toAt = Instant.parse(request.getToAt().trim());
        if (!toAt.isAfter(fromAt)) {
            throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "回填结束时间必须晚于起始时间");
        }
        String reqId = request.getRequestId() != null && !request.getRequestId().isBlank()
                ? request.getRequestId().trim()
                : UUID.randomUUID().toString();
        AiListenTaskSubEntities.BackfillEntity entity = enqueueBackfillInternal(
                task, fromAt, toAt, reqId, Boolean.TRUE.equals(request.getExcludeLegacyGenerated())
        );
        return toBackfillVO(entity);
    }

    @Override
    public PaginatedVO<SkillResponsesVO.BackfillVO> listBackfills(Long taskId, int page, int pageSize) {
        getRequiredTask(taskId);
        int offset = Math.max(0, (page - 1) * pageSize);
        List<AiListenTaskSubEntities.BackfillEntity> list = taskMapper.selectBackfillsByTask(taskId, offset, pageSize);
        long total = taskMapper.countBackfillsByTask(taskId);
        return PaginatedVO.of(list.stream().map(this::toBackfillVO).toList(), total, page, pageSize);
    }

    @Override
    public List<AiListenTaskSubEntities.BackfillEntity> listPendingBackfillEntities(int limit) {
        return taskMapper.selectPendingBackfills(limit);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateBackfillProgress(AiListenTaskSubEntities.BackfillEntity backfill) {
        taskMapper.updateBackfillProgress(backfill);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void recordTaskEvent(Long taskId, String eventType, String summary, Long jobId, Long backfillId) {
        AiListenTaskSubEntities.EventEntity event = new AiListenTaskSubEntities.EventEntity();
        event.setTaskId(taskId);
        event.setEventType(eventType);
        event.setJobId(jobId);
        event.setBackfillId(backfillId);
        event.setSummary(summary);
        event.setCreatedAt(Instant.now());
        taskMapper.insertEventWithJson(event);
    }

    @Override
    public PaginatedVO<SkillResponsesVO.ListenTaskEventVO> listEvents(Long taskId, int page, int pageSize) {
        getRequiredTask(taskId);
        int offset = Math.max(0, (page - 1) * pageSize);
        List<AiListenTaskSubEntities.EventEntity> rows = taskMapper.selectEventsByTask(taskId, offset, pageSize);
        long total = taskMapper.countEventsByTask(taskId);
        List<SkillResponsesVO.ListenTaskEventVO> items = rows.stream().map(e ->
                SkillResponsesVO.ListenTaskEventVO.builder()
                        .id(e.getId())
                        .eventType(e.getEventType())
                        .summary(e.getSummary())
                        .jobId(e.getJobId())
                        .backfillId(e.getBackfillId())
                        .createdAt(e.getCreatedAt())
                        .build()
        ).toList();
        return PaginatedVO.of(items, total, page, pageSize);
    }

    private AiListenTaskSubEntities.BackfillEntity enqueueBackfillInternal(AiListenTaskEntity task,
                                                                           Instant fromAt,
                                                                           Instant toAt,
                                                                           String requestId,
                                                                           boolean excludeLegacy) {
        Instant now = Instant.now();
        AiListenTaskSubEntities.BackfillEntity bf = new AiListenTaskSubEntities.BackfillEntity();
        bf.setTaskId(task.getId());
        bf.setRequestId(requestId);
        bf.setFromAt(fromAt);
        bf.setToAt(toAt);
        bf.setConfigSnapshot(jsonComponent.toJson(Map.of(
                "task_version", task.getConfigVersion(),
                SkillConstants.SCREENSHOT_ENABLED, Boolean.TRUE.equals(task.getScreenshotEnabled()),
                "exclude_legacy_generated", excludeLegacy
        )));
        bf.setStatus(BackfillStatusEnum.PENDING.getCode());
        bf.setScannedCount(0);
        bf.setEnqueuedCount(0);
        bf.setCreatedAt(now);
        bf.setUpdatedAt(now);
        taskMapper.insertBackfillWithJson(bf);
        recordTaskEvent(task.getId(), "backfill_requested", "发起历史内容回填任务", null, bf.getId());
        return bf;
    }

    private List<AiSkillEntity> validateAndResolveTaskSkills(List<Integer> skillIds) {
        if (skillIds == null || skillIds.isEmpty()) {
            throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "监听任务必须至少关联一项提示词或 Skill");
        }
        return skillService.resolveActiveSkillsInOrder(skillIds);
    }

    private void validatePublishChannels(List<String> channels, Integer qqBotId, List<String> qqGroups) {
        if (channels == null || channels.isEmpty()) {
            return;
        }
        if (channels.contains("qq")) {
            if (qqBotId == null || qqGroups == null || qqGroups.isEmpty()) {
                throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "开启 QQ 自动推送时必须选择发送机器人与至少一个目标群");
            }
            QqBotAccountEntity bot = qqChannelService.getBotEntityOrNull(qqBotId);
            if (bot == null) {
                throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "选择的 QQ 机器人不存在");
            }
        }
    }

    private void syncSubscriptionsAndSkills(Long taskId,
                                            List<Integer> userIds,
                                            List<AiSkillEntity> orderedSkills,
                                            Instant now) {
        taskMapper.deleteSubscriptionsByTaskId(taskId);
        if (userIds != null) {
            for (Integer uid : userIds.stream().filter(Objects::nonNull).distinct().toList()) {
                AiListenTaskSubEntities.SubscriptionEntity sub = new AiListenTaskSubEntities.SubscriptionEntity();
                sub.setTaskId(taskId);
                sub.setMonitoredUserId(uid);
                sub.setEffectiveFrom(now);
                sub.setCreatedAt(now);
                taskMapper.insertSubscription(sub);
            }
        }
        taskMapper.deleteTaskSkillsByTaskId(taskId);
        int priority = 0;
        for (AiSkillEntity skill : orderedSkills) {
            AiListenTaskSubEntities.TaskSkillEntity ts = new AiListenTaskSubEntities.TaskSkillEntity();
            ts.setTaskId(taskId);
            ts.setSkillId(skill.getId());
            ts.setPriority(priority++);
            taskMapper.insertTaskSkill(ts);
        }
    }

    private AiListenTaskEntity getRequiredTask(Long id) {
        AiListenTaskEntity entity = taskMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "AI 监听任务不存在: id=" + id);
        }
        return entity;
    }

    private SkillResponsesVO.ListenTaskStatsVO queryStatsOrZero(Long taskId) {
        if (jobPorts.isEmpty()) {
            return new SkillResponsesVO.ListenTaskStatsVO(0, 0, 0, 0, 0, 0, 0, 0);
        }
        return jobPorts.get(0).queryListenTaskStats(taskId);
    }

    private long countPendingOldJobs(Long taskId, int latestVersion) {
        if (jobPorts.isEmpty()) {
            return 0L;
        }
        return jobPorts.get(0).countPendingOldSnapshotJobs(taskId, latestVersion);
    }

    private SkillResponsesVO.ListenTaskVO toTaskVO(AiListenTaskEntity e) {
        List<Integer> userIds = taskMapper.selectSubscribedUserIds(e.getId());
        List<Integer> skillIds = taskMapper.selectOrderedSkillIds(e.getId());

        List<MonitoredUserEntity> userEntities = Boolean.TRUE.equals(e.getAllMonitoredUsers())
                ? monitoredUserService.listAllActiveOrPausedEntities()
                : new ArrayList<>(monitoredUserService.mapByIds(userIds).values());
        List<SkillResponsesVO.ListenTaskAccountItemVO> accountItems = userEntities.stream()
                .map(u -> SkillResponsesVO.ListenTaskAccountItemVO.builder()
                        .id(u.getId())
                        .username(u.getUsername())
                        .displayName(u.getDisplayName())
                        .isActive(u.getIsActive())
                        .status(u.getStatus())
                        .build())
                .toList();

        List<SkillResponsesVO.AiSkillVO> skillItems = new ArrayList<>();
        for (Integer sid : skillIds) {
            try {
                List<AiSkillEntity> resolved = skillService.resolveActiveSkillsInOrder(List.of(sid));
                if (!resolved.isEmpty()) {
                    skillItems.add(skillService.toSkillVO(resolved.get(0)));
                }
            } catch (Exception ignored) {
            }
        }

        ListenTaskJobPort.AiDataSourceBrief ds = jobPorts.isEmpty()
                ? new ListenTaskJobPort.AiDataSourceBrief(false, false, null, null, null, null)
                : jobPorts.get(0).getAiDataSourceBrief();

        List<String> depReasons = new ArrayList<>();
        if (!Boolean.TRUE.equals(skillService.getAiSettingEntity().getEnabled())) {
            depReasons.add("AI 创作总开关尚未启用");
        }
        if (!ds.configured()) {
            depReasons.add("尚未配置 AI 数据源");
        }
        if (skillItems.size() < skillIds.size()) {
            depReasons.add("部分关联的提示词或 Skill 已被停用或删除");
        }

        List<String> healthReasons = new ArrayList<>();
        if (e.getQueueHoldReason() != null) {
            healthReasons.add("配置更新后存在待确认的旧队列决策");
        }

        return SkillResponsesVO.ListenTaskVO.builder()
                .id(e.getId())
                .ownerAdminId(e.getOwnerAdminId())
                .name(e.getName())
                .desiredState(e.getDesiredState())
                .queueHoldReason(e.getQueueHoldReason())
                .allMonitoredUsers(e.getAllMonitoredUsers())
                .monitoredUserIds(userIds)
                .accounts(accountItems)
                .listenMode(e.getListenMode())
                .skillIds(skillIds)
                .skills(skillItems)
                .autoPublishChannels(jsonComponent.toStringListOrEmpty(e.getAutoPublishChannels()))
                .screenshotEnabled(e.getScreenshotEnabled())
                .qqBotId(e.getQqBotId())
                .qqGroupOpenids(jsonComponent.toStringListOrEmpty(e.getQqGroupOpenids()))
                .featureCode(e.getFeatureCode())
                .configVersion(e.getConfigVersion())
                .initialSyncDays(e.getInitialSyncDays())
                .maxAttemptsOverride(e.getMaxAttemptsOverride())
                .languageOverride(e.getLanguageOverride())
                .toneOverride(e.getToneOverride())
                .maxOutputTokensOverride(e.getMaxOutputTokensOverride())
                .health(new SkillResponsesVO.StatusReasonsVO(
                        healthReasons.isEmpty() ? "healthy" : "degraded", healthReasons))
                .dependency(new SkillResponsesVO.StatusReasonsVO(
                        depReasons.isEmpty() ? "ready" : "missing", depReasons))
                .stats(queryStatsOrZero(e.getId()))
                .dataSourceName(ds.name())
                .dataSourceModel(ds.model())
                .dataSourceReady(ds.ready())
                .activatedAt(e.getActivatedAt())
                .effectiveFrom(e.getEffectiveFrom())
                .archivedAt(e.getArchivedAt())
                .createdAt(e.getCreatedAt())
                .updatedAt(e.getUpdatedAt())
                .build();
    }

    private SkillResponsesVO.BackfillVO toBackfillVO(AiListenTaskSubEntities.BackfillEntity bf) {
        return SkillResponsesVO.BackfillVO.builder()
                .id(bf.getId())
                .taskId(bf.getTaskId())
                .requestId(bf.getRequestId())
                .fromAt(bf.getFromAt())
                .toAt(bf.getToAt())
                .status(bf.getStatus())
                .scannedCount(bf.getScannedCount())
                .enqueuedCount(bf.getEnqueuedCount())
                .lastError(bf.getLastError())
                .createdAt(bf.getCreatedAt())
                .updatedAt(bf.getUpdatedAt())
                .build();
    }
}
