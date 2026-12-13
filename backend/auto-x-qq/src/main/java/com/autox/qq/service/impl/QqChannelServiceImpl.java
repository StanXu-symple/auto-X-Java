package com.autox.qq.service.impl;

import com.autox.common.components.CredentialCipherComponent;
import com.autox.common.components.JsonComponent;
import com.autox.common.constant.CommonConstants;
import com.autox.common.constant.SettingKeyConstants;
import com.autox.common.dto.IngestedTweetEventDTO;
import com.autox.common.enums.ErrorCodeEnum;
import com.autox.common.enums.ListenModeEnum;
import com.autox.common.enums.VerificationStatusEnum;
import com.autox.common.exception.BusinessException;
import com.autox.common.vo.PaginatedVO;
import com.autox.poller.entity.AppSettingEntity;
import com.autox.poller.entity.MonitoredUserEntity;
import com.autox.poller.entity.TweetEntity;
import com.autox.poller.mapper.AppSettingMapper;
import com.autox.poller.service.MonitoredUserService;
import com.autox.poller.service.TweetService;
import com.autox.qq.components.QqOpenApiClient;
import com.autox.qq.components.QqScheduleCalculatorComponent;
import com.autox.qq.components.QqTemplateRendererComponent;
import com.autox.qq.constant.QqConstants;
import com.autox.qq.dto.QqRequestsDTO;
import com.autox.qq.entity.QqBotAccountEntity;
import com.autox.qq.entity.QqDeliveryEntity;
import com.autox.qq.entity.QqJoinedGroupEntity;
import com.autox.qq.entity.QqMessageTemplateEntity;
import com.autox.qq.entity.QqNotificationTargetEntity;
import com.autox.qq.entity.QqPlaceholderEntity;
import com.autox.qq.entity.QqScheduledTaskBotEntity;
import com.autox.qq.entity.QqScheduledTaskEntity;
import com.autox.qq.entity.QqScheduledTaskGroupEntity;
import com.autox.qq.entity.QqTargetSubscriptionEntity;
import com.autox.qq.enums.QqDeliveryKindEnum;
import com.autox.qq.enums.QqDeliveryStatusEnum;
import com.autox.qq.mapper.QqBotAccountMapper;
import com.autox.qq.mapper.QqDeliveryMapper;
import com.autox.qq.mapper.QqJoinedGroupMapper;
import com.autox.qq.mapper.QqMessageTemplateMapper;
import com.autox.qq.mapper.QqNotificationTargetMapper;
import com.autox.qq.mapper.QqPlaceholderMapper;
import com.autox.qq.mapper.QqScheduledTaskMapper;
import com.autox.qq.service.QqChannelService;
import com.autox.qq.vo.QqResponsesVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 腾讯 QQ 开放平台渠道服务实现类
 * 完整承载机器人凭据加密管理、群目标订阅与模板占位符校验渲染、定时任务时间推算、
 * Outbox 幂等投递与退避重试、以及 QQ 平台 Ed25519 Webhook 回调验签与群列表维护
 */
@Slf4j
@Service
public class QqChannelServiceImpl implements QqChannelService {

    private final QqBotAccountMapper botMapper;
    private final QqJoinedGroupMapper joinedGroupMapper;
    private final QqNotificationTargetMapper targetMapper;
    private final QqPlaceholderMapper placeholderMapper;
    private final QqMessageTemplateMapper templateMapper;
    private final QqScheduledTaskMapper taskMapper;
    private final QqDeliveryMapper deliveryMapper;
    private final AppSettingMapper appSettingMapper;
    private final MonitoredUserService monitoredUserService;
    private final TweetService tweetService;
    private final CredentialCipherComponent cipherComponent;
    private final JsonComponent jsonComponent;
    private final QqOpenApiClient qqOpenApiClient;
    private final QqTemplateRendererComponent templateRenderer;
    private final QqScheduleCalculatorComponent scheduleCalculator;

    public QqChannelServiceImpl(QqBotAccountMapper botMapper,
                                QqJoinedGroupMapper joinedGroupMapper,
                                QqNotificationTargetMapper targetMapper,
                                QqPlaceholderMapper placeholderMapper,
                                QqMessageTemplateMapper templateMapper,
                                QqScheduledTaskMapper taskMapper,
                                QqDeliveryMapper deliveryMapper,
                                AppSettingMapper appSettingMapper,
                                MonitoredUserService monitoredUserService,
                                TweetService tweetService,
                                CredentialCipherComponent cipherComponent,
                                JsonComponent jsonComponent,
                                QqOpenApiClient qqOpenApiClient,
                                QqTemplateRendererComponent templateRenderer,
                                QqScheduleCalculatorComponent scheduleCalculator) {
        this.botMapper = botMapper;
        this.joinedGroupMapper = joinedGroupMapper;
        this.targetMapper = targetMapper;
        this.placeholderMapper = placeholderMapper;
        this.templateMapper = templateMapper;
        this.taskMapper = taskMapper;
        this.deliveryMapper = deliveryMapper;
        this.appSettingMapper = appSettingMapper;
        this.monitoredUserService = monitoredUserService;
        this.tweetService = tweetService;
        this.cipherComponent = cipherComponent;
        this.jsonComponent = jsonComponent;
        this.qqOpenApiClient = qqOpenApiClient;
        this.templateRenderer = templateRenderer;
        this.scheduleCalculator = scheduleCalculator;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void ensureDefaultPlaceholdersSeeded() {
        Instant now = Instant.now();
        AppSettingEntity seedFlag = new AppSettingEntity();
        seedFlag.setKey(SettingKeyConstants.KEY_QQ_PLACEHOLDER_SEEDED);
        seedFlag.setValue(jsonComponent.toJson(Map.of(SettingKeyConstants.FIELD_INITIALIZED, true)));
        seedFlag.setUpdatedAt(now);

        // 仅首次初始化一次；管理员后续手工删除的默认占位符在重启后不会复活
        int claimed = appSettingMapper.insertIfAbsent(seedFlag);
        if (claimed <= 0) {
            return;
        }
        for (Map<String, String> item : QqConstants.DEFAULT_PLACEHOLDERS) {
            QqPlaceholderEntity entity = new QqPlaceholderEntity();
            entity.setPlaceholder(item.get("placeholder"));
            entity.setSourceField(item.get("source_field"));
            entity.setCreatedAt(now);
            entity.setUpdatedAt(now);
            placeholderMapper.insertIgnoreConflict(entity);
        }
    }

    @Override
    public QqResponsesVO.OverviewVO getOverview() {
        long totalBots = botMapper.selectCount(null);
        long enabledBots = botMapper.selectCount(new LambdaQueryWrapper<QqBotAccountEntity>()
                .eq(QqBotAccountEntity::getIsEnabled, Boolean.TRUE));
        long enabledTargets = targetMapper.selectCount(new LambdaQueryWrapper<QqNotificationTargetEntity>()
                .eq(QqNotificationTargetEntity::getIsEnabled, Boolean.TRUE));
        long queued = deliveryMapper.selectCount(new LambdaQueryWrapper<QqDeliveryEntity>()
                .in(QqDeliveryEntity::getStatus,
                        QqDeliveryStatusEnum.QUEUED.getCode(),
                        QqDeliveryStatusEnum.SENDING.getCode(),
                        QqDeliveryStatusEnum.RETRY_WAIT.getCode()));
        long failed = deliveryMapper.selectCount(new LambdaQueryWrapper<QqDeliveryEntity>()
                .eq(QqDeliveryEntity::getStatus, QqDeliveryStatusEnum.FAILED.getCode()));

        return QqResponsesVO.OverviewVO.builder()
                .totalBots(totalBots)
                .enabledBots(enabledBots)
                .enabledTargets(enabledTargets)
                .queuedDeliveries(queued)
                .failedDeliveries(failed)
                .workerStatus(CommonConstants.WORKER_STATUS_ONLINE)
                .workerLastHeartbeat(Instant.now())
                .build();
    }

    @Override
    public Object listBots(Integer page, Integer pageSize) {
        LambdaQueryWrapper<QqBotAccountEntity> wrapper = new LambdaQueryWrapper<QqBotAccountEntity>()
                .orderByDesc(QqBotAccountEntity::getCreatedAt);
        if (page == null) {
            return botMapper.selectList(wrapper).stream().map(this::toBotVO).toList();
        }
        int safeSize = pageSize == null || pageSize < 1 ? CommonConstants.DEFAULT_PAGE_SIZE : pageSize;
        Page<QqBotAccountEntity> mpPage = botMapper.selectPage(new Page<>(page, safeSize), wrapper);
        List<QqResponsesVO.BotAccountVO> items = mpPage.getRecords().stream().map(this::toBotVO).toList();
        return PaginatedVO.of(items, mpPage.getTotal(), page, safeSize);
    }

    @Override
    public QqBotAccountEntity getBotEntityOrNull(Integer botId) {
        return botId == null ? null : botMapper.selectById(botId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public QqResponsesVO.BotAccountVO createBot(QqRequestsDTO.BotCreateDTO request) {
        String appId = request.getAppId().trim();
        if (botMapper.selectByAppId(appId) != null) {
            throw new BusinessException(ErrorCodeEnum.CONFLICT, "该 AppID 机器人已存在: " + appId);
        }
        String rawSecret = request.getAppSecret().trim();
        Instant now = Instant.now();

        QqBotAccountEntity entity = new QqBotAccountEntity();
        entity.setName(request.getName().trim());
        entity.setAppId(appId);
        entity.setEncryptedAppSecret(cipherComponent.encrypt(rawSecret));
        entity.setSecretHint(cipherComponent.maskSecretHint(rawSecret));
        entity.setSecretFingerprint(cipherComponent.sha256Hex(rawSecret));
        entity.setIsEnabled(request.getIsEnabled() == null || request.getIsEnabled());
        entity.setVerificationStatus(VerificationStatusEnum.UNVERIFIED.getCode());
        entity.setVersion(1);
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        botMapper.insert(entity);
        return toBotVO(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public QqResponsesVO.BotAccountVO updateBot(Integer id, QqRequestsDTO.BotUpdateDTO request) {
        QqBotAccountEntity entity = getRequiredBot(id);
        boolean credentialChanged = false;
        if (request.getName() != null && !request.getName().isBlank()) {
            entity.setName(request.getName().trim());
        }
        if (request.getAppId() != null && !request.getAppId().isBlank()
                && !request.getAppId().trim().equals(entity.getAppId())) {
            String newAppId = request.getAppId().trim();
            if (botMapper.selectByAppId(newAppId) != null) {
                throw new BusinessException(ErrorCodeEnum.CONFLICT, "目标 AppID 已被其他机器人占用");
            }
            entity.setAppId(newAppId);
            credentialChanged = true;
        }
        if (request.getAppSecret() != null && !request.getAppSecret().isBlank()) {
            String rawSecret = request.getAppSecret().trim();
            entity.setEncryptedAppSecret(cipherComponent.encrypt(rawSecret));
            entity.setSecretHint(cipherComponent.maskSecretHint(rawSecret));
            entity.setSecretFingerprint(cipherComponent.sha256Hex(rawSecret));
            credentialChanged = true;
        }
        if (request.getIsEnabled() != null) {
            entity.setIsEnabled(request.getIsEnabled());
        }
        if (credentialChanged) {
            entity.setVersion((entity.getVersion() == null ? 1 : entity.getVersion()) + 1);
            entity.setVerificationStatus(VerificationStatusEnum.UNVERIFIED.getCode());
            entity.setLastError(null);
        }
        entity.setUpdatedAt(Instant.now());
        botMapper.updateById(entity);
        return toBotVO(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public QqResponsesVO.BotTestResultVO testBot(Integer id) {
        QqBotAccountEntity entity = getRequiredBot(id);
        Instant now = Instant.now();
        try {
            String plainSecret = cipherComponent.decrypt(entity.getEncryptedAppSecret());
            qqOpenApiClient.fetchAccessToken(entity.getAppId(), plainSecret);
            entity.setVerificationStatus(VerificationStatusEnum.VALID.getCode());
            entity.setLastVerifiedAt(now);
            entity.setLastError(null);
            entity.setUpdatedAt(now);
            botMapper.updateById(entity);
            return QqResponsesVO.BotTestResultVO.builder()
                    .valid(true)
                    .verificationStatus(VerificationStatusEnum.VALID.getCode())
                    .message("QQ 开放平台机器人凭证验证通过")
                    .checkedAt(now)
                    .build();
        } catch (BusinessException ex) {
            VerificationStatusEnum st = ex.getErrorCode() == ErrorCodeEnum.UNAUTHORIZED
                    ? VerificationStatusEnum.INVALID
                    : VerificationStatusEnum.ERROR;
            entity.setVerificationStatus(st.getCode());
            entity.setLastVerifiedAt(now);
            entity.setLastError(ex.getMessage());
            entity.setUpdatedAt(now);
            botMapper.updateById(entity);
            return QqResponsesVO.BotTestResultVO.builder()
                    .valid(false)
                    .verificationStatus(st.getCode())
                    .message(ex.getMessage())
                    .checkedAt(now)
                    .build();
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteBot(Integer id) {
        botMapper.deleteById(id);
    }

    @Override
    public List<QqResponsesVO.JoinedGroupVO> listJoinedGroups(Integer botId) {
        getRequiredBot(botId);
        List<QqJoinedGroupEntity> groups = joinedGroupMapper.selectActiveByBotId(botId);
        List<QqNotificationTargetEntity> targets = targetMapper.selectList(
                new LambdaQueryWrapper<QqNotificationTargetEntity>().eq(QqNotificationTargetEntity::getBotId, botId)
        );
        Map<String, QqNotificationTargetEntity> targetByOpenid = new HashMap<>();
        for (QqNotificationTargetEntity t : targets) {
            targetByOpenid.put(t.getGroupOpenid(), t);
        }

        return groups.stream().map(g -> {
            QqNotificationTargetEntity matchedTarget = targetByOpenid.get(g.getGroupOpenid());
            String displayName = matchedTarget != null ? matchedTarget.getName() : g.getGroupName();
            return QqResponsesVO.JoinedGroupVO.builder()
                    .groupOpenid(g.getGroupOpenid())
                    .name(displayName)
                    .targetId(matchedTarget != null ? matchedTarget.getId() : null)
                    .lastEventAt(g.getLastEventAt())
                    .build();
        }).toList();
    }

    @Override
    public Object listTargets(Integer page, Integer pageSize) {
        LambdaQueryWrapper<QqNotificationTargetEntity> wrapper = new LambdaQueryWrapper<QqNotificationTargetEntity>()
                .orderByDesc(QqNotificationTargetEntity::getCreatedAt);
        if (page == null) {
            return targetMapper.selectList(wrapper).stream().map(this::toTargetVO).toList();
        }
        int safeSize = pageSize == null || pageSize < 1 ? CommonConstants.DEFAULT_PAGE_SIZE : pageSize;
        Page<QqNotificationTargetEntity> mpPage = targetMapper.selectPage(new Page<>(page, safeSize), wrapper);
        List<QqResponsesVO.TargetVO> items = mpPage.getRecords().stream().map(this::toTargetVO).toList();
        return PaginatedVO.of(items, mpPage.getTotal(), page, safeSize);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public QqResponsesVO.TargetVO createTarget(QqRequestsDTO.TargetSaveDTO request) {
        QqBotAccountEntity bot = getRequiredBot(request.getBotId());
        if (request.getGroupOpenid() == null || request.getGroupOpenid().isBlank()) {
            throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "群 OpenID 不能为空");
        }
        List<QqPlaceholderEntity> placeholders = placeholderMapper.selectList(null);
        templateRenderer.validateTemplate(request.getMessageTemplate(), request.getTemplateVariables(), placeholders);

        Instant now = Instant.now();
        QqNotificationTargetEntity entity = new QqNotificationTargetEntity();
        entity.setBotId(bot.getId());
        entity.setName(request.getName() != null && !request.getName().isBlank()
                ? request.getName().trim()
                : request.getGroupOpenid().trim());
        entity.setGroupOpenid(request.getGroupOpenid().trim());
        entity.setIsEnabled(request.getIsEnabled() == null || request.getIsEnabled());
        entity.setAllMonitoredUsers(Boolean.TRUE.equals(request.getAllMonitoredUsers()));
        entity.setListenMode(ListenModeEnum.fromCode(request.getListenMode()).getCode());
        entity.setInitialSyncDays(request.getInitialSyncDays());
        entity.setMessageTemplate(request.getMessageTemplate());
        entity.setTemplateVariables(jsonComponent.toJson(
                request.getTemplateVariables() != null ? request.getTemplateVariables() : Collections.emptyMap()
        ));
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        targetMapper.insertTargetWithJson(entity);

        syncTargetSubscriptions(entity.getId(), request.getMonitoredUserIds(), now);
        return toTargetVO(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public QqResponsesVO.TargetVO updateTarget(Integer id, QqRequestsDTO.TargetSaveDTO request) {
        QqNotificationTargetEntity entity = getRequiredTarget(id);
        if (request.getBotId() != null) {
            getRequiredBot(request.getBotId());
            entity.setBotId(request.getBotId());
        }
        if (request.getName() != null && !request.getName().isBlank()) {
            entity.setName(request.getName().trim());
        }
        if (request.getGroupOpenid() != null && !request.getGroupOpenid().isBlank()) {
            entity.setGroupOpenid(request.getGroupOpenid().trim());
        }
        if (request.getIsEnabled() != null) {
            entity.setIsEnabled(request.getIsEnabled());
        }
        if (request.getAllMonitoredUsers() != null) {
            entity.setAllMonitoredUsers(request.getAllMonitoredUsers());
        }
        if (request.getListenMode() != null) {
            entity.setListenMode(ListenModeEnum.fromCode(request.getListenMode()).getCode());
        }
        if (request.getInitialSyncDays() != null) {
            entity.setInitialSyncDays(request.getInitialSyncDays());
        }
        Map<String, String> vars = request.getTemplateVariables() != null
                ? request.getTemplateVariables()
                : parseStringMap(entity.getTemplateVariables());
        String tpl = request.getMessageTemplate() != null ? request.getMessageTemplate() : entity.getMessageTemplate();
        templateRenderer.validateTemplate(tpl, vars, placeholderMapper.selectList(null));

        entity.setMessageTemplate(tpl);
        entity.setTemplateVariables(jsonComponent.toJson(vars));
        Instant now = Instant.now();
        entity.setUpdatedAt(now);
        targetMapper.updateTargetWithJson(entity);

        if (request.getMonitoredUserIds() != null) {
            syncTargetSubscriptions(entity.getId(), request.getMonitoredUserIds(), now);
        }
        return toTargetVO(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> testTarget(Integer id) {
        QqNotificationTargetEntity target = getRequiredTarget(id);
        QqBotAccountEntity bot = getRequiredBot(target.getBotId());
        Instant now = Instant.now();

        QqDeliveryEntity delivery = new QqDeliveryEntity();
        delivery.setTargetId(target.getId());
        delivery.setKind(QqDeliveryKindEnum.TEST.getCode());
        delivery.setIdempotencyKey("test:" + target.getId() + ":" + UUID.randomUUID());
        delivery.setBotName(bot.getName());
        delivery.setBotAppId(bot.getAppId());
        delivery.setBotVersion(bot.getVersion());
        delivery.setTargetName(target.getName());
        delivery.setGroupOpenid(target.getGroupOpenid());
        delivery.setMessageBody("【X Sentinel 连通测试】群推送目标「" + target.getName() + "」配置正常。");
        delivery.setStatus(QqDeliveryStatusEnum.QUEUED.getCode());
        delivery.setAttempts(0);
        delivery.setMaxAttempts(QqConstants.DEFAULT_DELIVERY_MAX_ATTEMPTS);
        delivery.setNextAttemptAt(now);
        delivery.setCreatedAt(now);
        delivery.setUpdatedAt(now);
        deliveryMapper.insertDeliveryIdempotent(delivery);

        return Map.of(
                "message", "测试推送已加入队列",
                "delivery_id", delivery.getId()
        );
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteTarget(Integer id) {
        targetMapper.deleteById(id);
    }

    @Override
    public PaginatedVO<QqResponsesVO.DeliveryVO> listDeliveries(int page, int pageSize, String status, Integer taskId) {
        LambdaQueryWrapper<QqDeliveryEntity> wrapper = new LambdaQueryWrapper<>();
        if (status != null && !status.isBlank()) {
            wrapper.eq(QqDeliveryEntity::getStatus, status.trim());
        }
        if (taskId != null) {
            wrapper.eq(QqDeliveryEntity::getTaskId, taskId);
        }
        wrapper.orderByDesc(QqDeliveryEntity::getCreatedAt).orderByDesc(QqDeliveryEntity::getId);

        Page<QqDeliveryEntity> mpPage = deliveryMapper.selectPage(new Page<>(page, pageSize), wrapper);
        List<QqResponsesVO.DeliveryVO> items = mpPage.getRecords().stream().map(this::toDeliveryVO).toList();
        return PaginatedVO.of(items, mpPage.getTotal(), page, pageSize);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> retryDelivery(Long id) {
        QqDeliveryEntity delivery = deliveryMapper.selectById(id);
        if (delivery == null) {
            throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "投递记录不存在: id=" + id);
        }
        Instant now = Instant.now();
        delivery.setStatus(QqDeliveryStatusEnum.QUEUED.getCode());
        delivery.setAttempts(0);
        delivery.setNextAttemptAt(now);
        delivery.setLastError(null);
        delivery.setClaimToken(null);
        delivery.setLeaseExpiresAt(null);
        delivery.setUpdatedAt(now);
        deliveryMapper.updateById(delivery);
        return Map.of("message", "投递记录已重新加入发送队列", "delivery_id", delivery.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteDelivery(Long id) {
        deliveryMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void clearAllDeliveries() {
        deliveryMapper.deleteAllDeliveries();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public QqResponsesVO.BatchPushResultVO batchPushTweets(QqRequestsDTO.BatchPushDTO request) {
        QqBotAccountEntity bot = getRequiredBot(request.getBotId());
        if (request.getGroupOpenids() == null || request.getGroupOpenids().isEmpty()) {
            throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "请至少选择一个推送目标群");
        }
        if (request.getTweetIds() == null || request.getTweetIds().isEmpty()) {
            throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "请至少选择一条要推送的推文");
        }
        List<TweetEntity> tweets = tweetService.listEntitiesByDbIds(request.getTweetIds());
        Map<Integer, MonitoredUserEntity> userMap = monitoredUserService.mapByIds(
                tweets.stream().map(TweetEntity::getMonitoredUserId).distinct().toList()
        );

        Instant now = Instant.now();
        List<Long> deliveryIds = new ArrayList<>();
        String batchToken = UUID.randomUUID().toString();

        for (String groupOpenid : request.getGroupOpenids()) {
            for (TweetEntity tweet : tweets) {
                MonitoredUserEntity user = userMap.get(tweet.getMonitoredUserId());
                String username = user != null ? user.getUsername() : "x";
                String body = "@" + username + "\n" + tweet.getText()
                        + "\nhttps://x.com/" + username + "/status/" + tweet.getTweetId();

                QqDeliveryEntity delivery = new QqDeliveryEntity();
                delivery.setSourceTweetId(tweet.getId());
                delivery.setKind(QqDeliveryKindEnum.BATCH.getCode());
                delivery.setIdempotencyKey("batch:" + batchToken + ":" + groupOpenid + ":" + tweet.getId());
                delivery.setBotName(bot.getName());
                delivery.setBotAppId(bot.getAppId());
                delivery.setBotVersion(bot.getVersion());
                delivery.setTargetName(groupOpenid);
                delivery.setGroupOpenid(groupOpenid.trim());
                delivery.setMessageBody(body);
                delivery.setStatus(QqDeliveryStatusEnum.QUEUED.getCode());
                delivery.setAttempts(0);
                delivery.setMaxAttempts(QqConstants.DEFAULT_DELIVERY_MAX_ATTEMPTS);
                delivery.setNextAttemptAt(now);
                delivery.setCreatedAt(now);
                delivery.setUpdatedAt(now);
                deliveryMapper.insertDeliveryIdempotent(delivery);
                if (delivery.getId() != null) {
                    deliveryIds.add(delivery.getId());
                }
            }
        }
        return QqResponsesVO.BatchPushResultVO.builder()
                .message("已创建 " + deliveryIds.size() + " 条批量推送任务")
                .deliveryIds(deliveryIds)
                .batchCount(deliveryIds.size())
                .build();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<Long> enqueueArticlePublishDeliveries(Long articleId,
                                                      String publishAttemptId,
                                                      Integer botId,
                                                      List<String> groupOpenids,
                                                      String title,
                                                      String content) {
        QqBotAccountEntity bot = getRequiredBot(botId);
        if (groupOpenids == null || groupOpenids.isEmpty()) {
            throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "QQ 发布必须指定至少一个目标群 OpenID");
        }
        Instant now = Instant.now();
        String body = "【" + title + "】\n\n" + content;
        List<Long> ids = new ArrayList<>();
        int seq = 1;
        for (String groupOpenid : groupOpenids) {
            QqDeliveryEntity delivery = new QqDeliveryEntity();
            delivery.setArticleId(articleId);
            delivery.setArticlePublishAttemptId(publishAttemptId);
            delivery.setSequence(seq++);
            delivery.setKind(QqDeliveryKindEnum.ARTICLE.getCode());
            delivery.setIdempotencyKey("article:" + publishAttemptId + ":" + groupOpenid);
            delivery.setBotName(bot.getName());
            delivery.setBotAppId(bot.getAppId());
            delivery.setBotVersion(bot.getVersion());
            delivery.setTargetName(groupOpenid);
            delivery.setGroupOpenid(groupOpenid.trim());
            delivery.setMessageBody(body);
            delivery.setStatus(QqDeliveryStatusEnum.QUEUED.getCode());
            delivery.setAttempts(0);
            delivery.setMaxAttempts(QqConstants.DEFAULT_DELIVERY_MAX_ATTEMPTS);
            delivery.setNextAttemptAt(now);
            delivery.setCreatedAt(now);
            delivery.setUpdatedAt(now);
            deliveryMapper.insertDeliveryIdempotent(delivery);
            if (delivery.getId() != null) {
                ids.add(delivery.getId());
            }
        }
        return ids;
    }

    @Override
    public List<Map<String, String>> listPlaceholderSourceFields() {
        return QqConstants.PLACEHOLDER_SOURCE_FIELDS;
    }

    @Override
    public Object listPlaceholders(Integer page, Integer pageSize) {
        LambdaQueryWrapper<QqPlaceholderEntity> wrapper = new LambdaQueryWrapper<QqPlaceholderEntity>()
                .orderByAsc(QqPlaceholderEntity::getId);
        if (page == null) {
            return placeholderMapper.selectList(wrapper).stream().map(this::toPlaceholderVO).toList();
        }
        int safeSize = pageSize == null || pageSize < 1 ? CommonConstants.DEFAULT_PAGE_SIZE : pageSize;
        Page<QqPlaceholderEntity> mpPage = placeholderMapper.selectPage(new Page<>(page, safeSize), wrapper);
        List<QqResponsesVO.PlaceholderVO> items = mpPage.getRecords().stream().map(this::toPlaceholderVO).toList();
        return PaginatedVO.of(items, mpPage.getTotal(), page, safeSize);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public QqResponsesVO.PlaceholderVO createPlaceholder(QqRequestsDTO.PlaceholderSaveDTO request) {
        validatePlaceholderInput(request);
        Instant now = Instant.now();
        QqPlaceholderEntity entity = new QqPlaceholderEntity();
        entity.setPlaceholder(request.getPlaceholder().trim());
        entity.setSourceField(request.getSourceField().trim());
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        int inserted = placeholderMapper.insertIgnoreConflict(entity);
        if (inserted <= 0) {
            throw new BusinessException(ErrorCodeEnum.CONFLICT, "占位符 " + entity.getPlaceholder() + " 已存在");
        }
        return toPlaceholderVO(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public QqResponsesVO.PlaceholderVO updatePlaceholder(Integer id, QqRequestsDTO.PlaceholderSaveDTO request) {
        validatePlaceholderInput(request);
        QqPlaceholderEntity entity = placeholderMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "占位符不存在");
        }
        entity.setPlaceholder(request.getPlaceholder().trim());
        entity.setSourceField(request.getSourceField().trim());
        entity.setUpdatedAt(Instant.now());
        placeholderMapper.updateById(entity);
        return toPlaceholderVO(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deletePlaceholder(Integer id) {
        QqPlaceholderEntity entity = placeholderMapper.selectById(id);
        if (entity == null) {
            return;
        }
        String varName = entity.getPlaceholder().substring(1, entity.getPlaceholder().length() - 1);
        List<QqNotificationTargetEntity> allTargets = targetMapper.selectList(null);
        List<Map<String, Object>> referencingTargets = new ArrayList<>();
        for (QqNotificationTargetEntity target : allTargets) {
            Set<String> vars = templateRenderer.extractTemplateVariableNames(target.getMessageTemplate());
            if (vars.contains(varName)) {
                referencingTargets.add(Map.of(
                        "id", target.getId(),
                        "name", target.getName(),
                        "group_openid", target.getGroupOpenid(),
                        "is_enabled", Boolean.TRUE.equals(target.getIsEnabled())
                ));
            }
        }
        if (!referencingTargets.isEmpty()) {
            throw new BusinessException(
                    ErrorCodeEnum.QQ_PLACEHOLDER_IN_USE,
                    "占位符 " + entity.getPlaceholder() + " 正在被群通知目标引用，请先调整对应模板",
                    Map.of("targets", referencingTargets)
            );
        }
        placeholderMapper.deleteById(id);
    }

    @Override
    public PaginatedVO<QqResponsesVO.MessageTemplateVO> listMessageTemplates(int page, int pageSize, String search) {
        LambdaQueryWrapper<QqMessageTemplateEntity> wrapper = new LambdaQueryWrapper<>();
        if (search != null && !search.isBlank()) {
            wrapper.like(QqMessageTemplateEntity::getName, search.trim());
        }
        wrapper.orderByDesc(QqMessageTemplateEntity::getUpdatedAt);
        Page<QqMessageTemplateEntity> mpPage = templateMapper.selectPage(new Page<>(page, pageSize), wrapper);
        List<QqResponsesVO.MessageTemplateVO> items = mpPage.getRecords().stream().map(this::toTemplateVO).toList();
        return PaginatedVO.of(items, mpPage.getTotal(), page, pageSize);
    }

    @Override
    public QqResponsesVO.MessageTemplateVO getMessageTemplate(Integer id) {
        QqMessageTemplateEntity entity = templateMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "消息模板不存在");
        }
        return toTemplateVO(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public QqResponsesVO.MessageTemplateVO createMessageTemplate(QqRequestsDTO.MessageTemplateSaveDTO request) {
        templateRenderer.validateTemplate(
                request.getMessageTemplate(), request.getTemplateVariables(), placeholderMapper.selectList(null)
        );
        Instant now = Instant.now();
        QqMessageTemplateEntity entity = new QqMessageTemplateEntity();
        entity.setName(request.getName().trim());
        entity.setMessageTemplate(request.getMessageTemplate());
        entity.setTemplateVariables(jsonComponent.toJson(
                request.getTemplateVariables() != null ? request.getTemplateVariables() : Collections.emptyMap()
        ));
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        templateMapper.insertTemplateWithJson(entity);
        return toTemplateVO(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public QqResponsesVO.MessageTemplateVO updateMessageTemplate(Integer id, QqRequestsDTO.MessageTemplateSaveDTO request) {
        QqMessageTemplateEntity entity = templateMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "消息模板不存在");
        }
        templateRenderer.validateTemplate(
                request.getMessageTemplate(), request.getTemplateVariables(), placeholderMapper.selectList(null)
        );
        entity.setName(request.getName().trim());
        entity.setMessageTemplate(request.getMessageTemplate());
        entity.setTemplateVariables(jsonComponent.toJson(
                request.getTemplateVariables() != null ? request.getTemplateVariables() : Collections.emptyMap()
        ));
        entity.setUpdatedAt(Instant.now());
        templateMapper.updateTemplateWithJson(entity);
        return toTemplateVO(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteMessageTemplate(Integer id) {
        templateMapper.deleteById(id);
    }

    @Override
    public Object listScheduledTasks(Integer page, Integer pageSize) {
        LambdaQueryWrapper<QqScheduledTaskEntity> wrapper = new LambdaQueryWrapper<QqScheduledTaskEntity>()
                .orderByDesc(QqScheduledTaskEntity::getCreatedAt);
        if (page == null) {
            return taskMapper.selectList(wrapper).stream().map(this::toScheduledTaskVO).toList();
        }
        int safeSize = pageSize == null || pageSize < 1 ? CommonConstants.DEFAULT_PAGE_SIZE : pageSize;
        Page<QqScheduledTaskEntity> mpPage = taskMapper.selectPage(new Page<>(page, safeSize), wrapper);
        List<QqResponsesVO.ScheduledTaskVO> items = mpPage.getRecords().stream().map(this::toScheduledTaskVO).toList();
        long enabledTotal = taskMapper.selectCount(new LambdaQueryWrapper<QqScheduledTaskEntity>()
                .eq(QqScheduledTaskEntity::getIsEnabled, Boolean.TRUE));
        return QqResponsesVO.ScheduledTaskPageVO.of(PaginatedVO.of(items, mpPage.getTotal(), page, safeSize), enabledTotal);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public QqResponsesVO.ScheduledTaskVO createScheduledTask(QqRequestsDTO.ScheduledTaskSaveDTO request) {
        Instant now = Instant.now();
        Instant nextRun = scheduleCalculator.computeNextRunAt(
                request.getFrequency(), request.getIntervalValue(), request.getRunTime(),
                request.getWeekdays(), request.getMonthDay(), now
        );

        QqScheduledTaskEntity entity = new QqScheduledTaskEntity();
        entity.setName(request.getName().trim());
        entity.setMessage(request.getMessage());
        entity.setFrequency(request.getFrequency().trim());
        entity.setIntervalValue(request.getIntervalValue() == null ? 1 : request.getIntervalValue());
        entity.setRunTime(request.getRunTime() != null ? request.getRunTime().trim() : "09:00:00");
        entity.setWeekdays(joinWeekdays(request.getWeekdays()));
        entity.setMonthDay(request.getMonthDay());
        entity.setIsEnabled(request.getIsEnabled() == null || request.getIsEnabled());
        entity.setNextRunAt(nextRun);
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        taskMapper.insert(entity);

        syncTaskBindings(entity.getId(), request.getBotIds(), request.getGroups());
        if (Boolean.TRUE.equals(request.getSendImmediately())) {
            enqueueScheduledTaskDeliveries(entity, QqDeliveryKindEnum.SCHEDULED_MANUAL, now);
        }
        return toScheduledTaskVO(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public QqResponsesVO.ScheduledTaskVO updateScheduledTask(Integer id, QqRequestsDTO.ScheduledTaskSaveDTO request) {
        QqScheduledTaskEntity entity = getRequiredScheduledTask(id);
        Instant now = Instant.now();
        Instant nextRun = scheduleCalculator.computeNextRunAt(
                request.getFrequency(), request.getIntervalValue(), request.getRunTime(),
                request.getWeekdays(), request.getMonthDay(), now
        );

        entity.setName(request.getName().trim());
        entity.setMessage(request.getMessage());
        entity.setFrequency(request.getFrequency().trim());
        entity.setIntervalValue(request.getIntervalValue() == null ? 1 : request.getIntervalValue());
        entity.setRunTime(request.getRunTime() != null ? request.getRunTime().trim() : "09:00:00");
        entity.setWeekdays(joinWeekdays(request.getWeekdays()));
        entity.setMonthDay(request.getMonthDay());
        entity.setIsEnabled(request.getIsEnabled() == null || request.getIsEnabled());
        entity.setNextRunAt(nextRun);
        entity.setUpdatedAt(now);
        taskMapper.updateById(entity);

        syncTaskBindings(entity.getId(), request.getBotIds(), request.getGroups());
        return toScheduledTaskVO(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public QqResponsesVO.BatchPushResultVO pushScheduledTaskNow(Integer id) {
        QqScheduledTaskEntity entity = getRequiredScheduledTask(id);
        List<Long> ids = enqueueScheduledTaskDeliveries(entity, QqDeliveryKindEnum.SCHEDULED_MANUAL, Instant.now());
        return QqResponsesVO.BatchPushResultVO.builder()
                .message("定时任务已手动触发投递")
                .deliveryIds(ids)
                .batchCount(ids.size())
                .build();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteScheduledTask(Integer id) {
        taskMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void clearScheduledTaskHistory(Integer id) {
        deliveryMapper.deleteByTaskId(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void enqueueMatchingTargetsForTweets(List<IngestedTweetEventDTO> tweets) {
        if (tweets == null || tweets.isEmpty()) {
            return;
        }
        List<QqNotificationTargetEntity> enabledTargets = targetMapper.selectList(
                new LambdaQueryWrapper<QqNotificationTargetEntity>()
                        .eq(QqNotificationTargetEntity::getIsEnabled, Boolean.TRUE)
        );
        if (enabledTargets.isEmpty()) {
            return;
        }
        List<QqPlaceholderEntity> placeholders = placeholderMapper.selectList(null);
        Instant now = Instant.now();

        for (QqNotificationTargetEntity target : enabledTargets) {
            QqBotAccountEntity bot = botMapper.selectById(target.getBotId());
            if (bot == null || !Boolean.TRUE.equals(bot.getIsEnabled())) {
                continue;
            }
            List<Integer> subscribedIds = Boolean.TRUE.equals(target.getAllMonitoredUsers())
                    ? Collections.emptyList()
                    : targetMapper.selectSubscribedUserIds(target.getId());
            ListenModeEnum mode = ListenModeEnum.fromCode(target.getListenMode());
            Map<String, String> customVars = parseStringMap(target.getTemplateVariables());

            for (IngestedTweetEventDTO event : tweets) {
                if (!Boolean.TRUE.equals(target.getAllMonitoredUsers())
                        && !subscribedIds.contains(event.getMonitoredUserId())) {
                    continue;
                }
                if (!mode.matches(event.getTweetType())) {
                    continue;
                }
                TweetEntity tweetEntity = tweetService.getEntityByDbId(event.getTweetDbId());
                if (tweetEntity == null) {
                    continue;
                }
                MonitoredUserEntity userEntity = new MonitoredUserEntity();
                userEntity.setId(event.getMonitoredUserId());
                userEntity.setUsername(event.getUsername());
                userEntity.setDisplayName(event.getDisplayName());

                String rendered = templateRenderer.renderTweetNotification(
                        target.getMessageTemplate(), customVars, placeholders, tweetEntity, userEntity, target.getName()
                );

                QqDeliveryEntity delivery = new QqDeliveryEntity();
                delivery.setTargetId(target.getId());
                delivery.setSourceTweetId(tweetEntity.getId());
                delivery.setKind(QqDeliveryKindEnum.TWEET.getCode());
                delivery.setIdempotencyKey("tweet:" + target.getId() + ":" + tweetEntity.getId());
                delivery.setBotName(bot.getName());
                delivery.setBotAppId(bot.getAppId());
                delivery.setBotVersion(bot.getVersion());
                delivery.setTargetName(target.getName());
                delivery.setGroupOpenid(target.getGroupOpenid());
                delivery.setMessageBody(rendered);
                delivery.setStatus(QqDeliveryStatusEnum.QUEUED.getCode());
                delivery.setAttempts(0);
                delivery.setMaxAttempts(QqConstants.DEFAULT_DELIVERY_MAX_ATTEMPTS);
                delivery.setNextAttemptAt(now);
                delivery.setCreatedAt(now);
                delivery.setUpdatedAt(now);
                deliveryMapper.insertDeliveryIdempotent(delivery);
            }
        }
    }

    @Override
    public void processDueScheduledTasksAndDeliveries() {
        Instant now = Instant.now();
        // 第一步：扫描已到期的定时任务，生成投递记录并推进下一次触发时间
        List<QqScheduledTaskEntity> dueTasks = taskMapper.selectDueEnabledTasks(now, 10);
        for (QqScheduledTaskEntity task : dueTasks) {
            try {
                enqueueScheduledTaskDeliveries(task, QqDeliveryKindEnum.SCHEDULED, now);
                List<Integer> weekdays = parseWeekdays(task.getWeekdays());
                Instant next = scheduleCalculator.computeNextRunAt(
                        task.getFrequency(), task.getIntervalValue(), task.getRunTime(),
                        weekdays, task.getMonthDay(), now
                );
                task.setLastRunAt(now);
                task.setNextRunAt(next);
                task.setUpdatedAt(now);
                taskMapper.updateById(task);
            } catch (Exception ex) {
                log.error("推进 QQ 定时任务失败: taskId={}", task.getId(), ex);
            }
        }

        // 第二步：原子抢占并发送 Outbox 队列中的待投递消息
        String claimToken = UUID.randomUUID().toString();
        List<QqDeliveryEntity> claimedList = deliveryMapper.claimDueDeliveries(
                now, now.plusSeconds(90), claimToken, Thread.currentThread().getName(), 10
        );
        for (QqDeliveryEntity delivery : claimedList) {
            deliverSingleMessage(delivery);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> handleTencentWebhook(String signatureHex, String timestampHeader, String rawBody) {
        JsonNode root = jsonComponent.fromJson(rawBody, JsonNode.class);
        if (root == null) {
            throw new BusinessException(ErrorCodeEnum.BAD_REQUEST, "无效的 QQ Webhook JSON 请求体");
        }
        int op = root.path("op").asInt(-1);
        JsonNode dataNode = root.path("d");

        // 查找能够通过 Ed25519 验签或处理回调的启用机器人
        List<QqBotAccountEntity> bots = botMapper.selectList(
                new LambdaQueryWrapper<QqBotAccountEntity>().eq(QqBotAccountEntity::getIsEnabled, Boolean.TRUE)
        );
        if (bots.isEmpty()) {
            bots = botMapper.selectList(null);
        }

        if (op == QqConstants.WEBHOOK_OP_VERIFY) {
            String plainToken = dataNode.path("plain_token").asText("");
            String eventTs = dataNode.path("event_ts").asText("");
            if (bots.isEmpty()) {
                throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "尚未配置任何 QQ 机器人以响应平台验证");
            }
            String plainSecret = cipherComponent.decrypt(bots.get(0).getEncryptedAppSecret());
            String sig = qqOpenApiClient.signWebhookVerification(plainSecret, eventTs, plainToken);
            return Map.of("plain_token", plainToken, "signature", sig);
        }

        QqBotAccountEntity matchedBot = null;
        for (QqBotAccountEntity candidate : bots) {
            String plainSecret = cipherComponent.decrypt(candidate.getEncryptedAppSecret());
            if (qqOpenApiClient.verifyWebhookEventSignature(plainSecret, signatureHex, timestampHeader, rawBody)) {
                matchedBot = candidate;
                break;
            }
        }
        if (matchedBot == null) {
            throw new BusinessException(ErrorCodeEnum.UNAUTHORIZED, "QQ Webhook Ed25519 签名验证未通过");
        }

        if (op == QqConstants.WEBHOOK_OP_DISPATCH) {
            String eventType = root.path("t").asText("");
            String groupOpenid = dataNode.path("group_openid").asText("");
            if (!groupOpenid.isBlank()) {
                Instant eventTime = Instant.now();
                boolean joined = !QqConstants.EVENT_GROUP_DEL_ROBOT.equalsIgnoreCase(eventType);
                if (QqConstants.EVENT_GROUP_ADD_ROBOT.equalsIgnoreCase(eventType)
                        || QqConstants.EVENT_GROUP_DEL_ROBOT.equalsIgnoreCase(eventType)
                        || QqConstants.EVENT_GROUP_AT_MESSAGE.equalsIgnoreCase(eventType)) {
                    QqJoinedGroupEntity groupRecord = new QqJoinedGroupEntity();
                    groupRecord.setBotId(matchedBot.getId());
                    groupRecord.setAppId(matchedBot.getAppId());
                    groupRecord.setGroupOpenid(groupOpenid);
                    groupRecord.setIsJoined(joined);
                    groupRecord.setLastEventAt(eventTime);
                    groupRecord.setCreatedAt(eventTime);
                    groupRecord.setUpdatedAt(eventTime);
                    joinedGroupMapper.upsertJoinedGroup(groupRecord);
                }
            }
        }
        return Map.of("status", "ok");
    }

    private void deliverSingleMessage(QqDeliveryEntity delivery) {
        Instant now = Instant.now();
        try {
            QqBotAccountEntity bot = botMapper.selectByAppId(delivery.getBotAppId());
            if (bot == null || !Boolean.TRUE.equals(bot.getIsEnabled())) {
                throw new BusinessException(ErrorCodeEnum.SERVICE_UNAVAILABLE, "关联的 QQ 机器人不存在或已停用");
            }
            String plainSecret = cipherComponent.decrypt(bot.getEncryptedAppSecret());
            String providerMsgId = qqOpenApiClient.sendGroupTextMessage(
                    bot.getAppId(), plainSecret, delivery.getGroupOpenid(), delivery.getMessageBody()
            );

            delivery.setStatus(QqDeliveryStatusEnum.SENT.getCode());
            delivery.setProviderMessageId(providerMsgId);
            delivery.setLastError(null);
            delivery.setClaimToken(null);
            delivery.setLeaseExpiresAt(null);
            delivery.setCompletedAt(Instant.now());
            delivery.setUpdatedAt(Instant.now());
            deliveryMapper.updateById(delivery);
        } catch (Exception ex) {
            int attempts = delivery.getAttempts() == null ? 1 : delivery.getAttempts();
            int maxAttempts = delivery.getMaxAttempts() == null ? QqConstants.DEFAULT_DELIVERY_MAX_ATTEMPTS : delivery.getMaxAttempts();
            delivery.setLastError(ex.getMessage());
            delivery.setClaimToken(null);
            delivery.setLeaseExpiresAt(null);
            if (attempts >= maxAttempts) {
                delivery.setStatus(QqDeliveryStatusEnum.FAILED.getCode());
                delivery.setCompletedAt(now);
            } else {
                delivery.setStatus(QqDeliveryStatusEnum.RETRY_WAIT.getCode());
                delivery.setNextAttemptAt(now.plusSeconds(15L * (1L << Math.min(attempts, 5))));
            }
            delivery.setUpdatedAt(now);
            deliveryMapper.updateById(delivery);
        }
    }

    private List<Long> enqueueScheduledTaskDeliveries(QqScheduledTaskEntity task,
                                                      QqDeliveryKindEnum kind,
                                                      Instant now) {
        List<QqScheduledTaskGroupEntity> groups = taskMapper.selectGroupsByTaskId(task.getId());
        List<Long> ids = new ArrayList<>();
        String runToken = UUID.randomUUID().toString();
        for (QqScheduledTaskGroupEntity grp : groups) {
            QqBotAccountEntity bot = botMapper.selectById(grp.getBotId());
            if (bot == null || !Boolean.TRUE.equals(bot.getIsEnabled())) {
                continue;
            }
            QqDeliveryEntity delivery = new QqDeliveryEntity();
            delivery.setTaskId(task.getId());
            delivery.setKind(kind.getCode());
            delivery.setIdempotencyKey(kind.getCode() + ":" + task.getId() + ":" + runToken + ":" + grp.getGroupOpenid());
            delivery.setBotName(bot.getName());
            delivery.setBotAppId(bot.getAppId());
            delivery.setBotVersion(bot.getVersion());
            delivery.setTargetName(task.getName());
            delivery.setGroupOpenid(grp.getGroupOpenid());
            delivery.setMessageBody(task.getMessage());
            delivery.setStatus(QqDeliveryStatusEnum.QUEUED.getCode());
            delivery.setAttempts(0);
            delivery.setMaxAttempts(QqConstants.DEFAULT_DELIVERY_MAX_ATTEMPTS);
            delivery.setNextAttemptAt(now);
            delivery.setCreatedAt(now);
            delivery.setUpdatedAt(now);
            deliveryMapper.insertDeliveryIdempotent(delivery);
            if (delivery.getId() != null) {
                ids.add(delivery.getId());
            }
        }
        return ids;
    }

    private void syncTargetSubscriptions(Integer targetId, List<Integer> userIds, Instant now) {
        targetMapper.deleteSubscriptionsByTargetId(targetId);
        if (userIds != null) {
            for (Integer uid : userIds) {
                if (uid != null) {
                    targetMapper.insertSubscription(new QqTargetSubscriptionEntity(targetId, uid, now));
                }
            }
        }
    }

    private void syncTaskBindings(Integer taskId,
                                  List<Integer> botIds,
                                  List<QqRequestsDTO.TaskGroupItemDTO> groups) {
        taskMapper.deleteBotsByTaskId(taskId);
        taskMapper.deleteGroupsByTaskId(taskId);
        if (botIds != null) {
            for (Integer bid : botIds) {
                if (bid != null) {
                    taskMapper.insertTaskBot(new QqScheduledTaskBotEntity(taskId, bid));
                }
            }
        }
        if (groups != null) {
            for (QqRequestsDTO.TaskGroupItemDTO g : groups) {
                if (g.getBotId() != null && g.getGroupOpenid() != null && !g.getGroupOpenid().isBlank()) {
                    taskMapper.insertTaskGroup(new QqScheduledTaskGroupEntity(taskId, g.getBotId(), g.getGroupOpenid().trim()));
                }
            }
        }
    }

    private void validatePlaceholderInput(QqRequestsDTO.PlaceholderSaveDTO request) {
        String ph = request.getPlaceholder().trim();
        if (!QqConstants.PLACEHOLDER_PATTERN.matcher(ph).matches()) {
            throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "占位符格式必须形如 {field_name}，仅允许小写字母、数字和下划线");
        }
        boolean validSource = QqConstants.PLACEHOLDER_SOURCE_FIELDS.stream()
                .anyMatch(item -> item.get("value").equals(request.getSourceField().trim()));
        if (!validSource) {
            throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "不支持的占位符映射来源字段: " + request.getSourceField());
        }
    }

    private QqBotAccountEntity getRequiredBot(Integer id) {
        QqBotAccountEntity entity = botMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "QQ 机器人不存在: id=" + id);
        }
        return entity;
    }

    private QqNotificationTargetEntity getRequiredTarget(Integer id) {
        QqNotificationTargetEntity entity = targetMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "QQ 群通知目标不存在: id=" + id);
        }
        return entity;
    }

    private QqScheduledTaskEntity getRequiredScheduledTask(Integer id) {
        QqScheduledTaskEntity entity = taskMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "QQ 定时任务不存在: id=" + id);
        }
        return entity;
    }

    private Map<String, String> parseStringMap(String json) {
        if (json == null || json.isBlank()) {
            return Collections.emptyMap();
        }
        Map<String, String> map = jsonComponent.fromJson(json, new TypeReference<Map<String, String>>() {
        });
        return map != null ? map : Collections.emptyMap();
    }

    private String joinWeekdays(List<Integer> weekdays) {
        if (weekdays == null || weekdays.isEmpty()) {
            return "";
        }
        return weekdays.stream()
                .filter(d -> d != null && d >= 1 && d <= 7)
                .distinct()
                .sorted()
                .map(String::valueOf)
                .collect(Collectors.joining(","));
    }

    private List<Integer> parseWeekdays(String raw) {
        if (raw == null || raw.isBlank()) {
            return Collections.emptyList();
        }
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(Integer::valueOf)
                .toList();
    }

    private QqResponsesVO.BotAccountVO toBotVO(QqBotAccountEntity e) {
        return QqResponsesVO.BotAccountVO.builder()
                .id(e.getId())
                .name(e.getName())
                .appId(e.getAppId())
                .secretHint(e.getSecretHint())
                .isEnabled(e.getIsEnabled())
                .verificationStatus(e.getVerificationStatus())
                .version(e.getVersion())
                .lastVerifiedAt(e.getLastVerifiedAt())
                .lastError(e.getLastError())
                .createdAt(e.getCreatedAt())
                .updatedAt(e.getUpdatedAt())
                .build();
    }

    private QqResponsesVO.TargetVO toTargetVO(QqNotificationTargetEntity e) {
        QqBotAccountEntity bot = botMapper.selectById(e.getBotId());
        return QqResponsesVO.TargetVO.builder()
                .id(e.getId())
                .botId(e.getBotId())
                .botName(bot != null ? bot.getName() : "")
                .name(e.getName())
                .groupOpenid(e.getGroupOpenid())
                .isEnabled(e.getIsEnabled())
                .allMonitoredUsers(e.getAllMonitoredUsers())
                .monitoredUserIds(targetMapper.selectSubscribedUserIds(e.getId()))
                .listenMode(e.getListenMode())
                .initialSyncDays(e.getInitialSyncDays())
                .messageTemplate(e.getMessageTemplate())
                .templateVariables(parseStringMap(e.getTemplateVariables()))
                .createdAt(e.getCreatedAt())
                .updatedAt(e.getUpdatedAt())
                .build();
    }

    private QqResponsesVO.DeliveryVO toDeliveryVO(QqDeliveryEntity e) {
        return QqResponsesVO.DeliveryVO.builder()
                .id(e.getId())
                .taskId(e.getTaskId())
                .targetId(e.getTargetId())
                .sourceTweetId(e.getSourceTweetId())
                .articleId(e.getArticleId())
                .kind(e.getKind())
                .botName(e.getBotName())
                .botAppId(e.getBotAppId())
                .targetName(e.getTargetName())
                .groupOpenid(e.getGroupOpenid())
                .messageBody(e.getMessageBody())
                .status(e.getStatus())
                .attempts(e.getAttempts())
                .maxAttempts(e.getMaxAttempts())
                .nextAttemptAt(e.getNextAttemptAt())
                .providerMessageId(e.getProviderMessageId())
                .lastError(e.getLastError())
                .startedAt(e.getStartedAt())
                .completedAt(e.getCompletedAt())
                .createdAt(e.getCreatedAt())
                .updatedAt(e.getUpdatedAt())
                .build();
    }

    private QqResponsesVO.PlaceholderVO toPlaceholderVO(QqPlaceholderEntity e) {
        return QqResponsesVO.PlaceholderVO.builder()
                .id(e.getId())
                .placeholder(e.getPlaceholder())
                .sourceField(e.getSourceField())
                .createdAt(e.getCreatedAt())
                .updatedAt(e.getUpdatedAt())
                .build();
    }

    private QqResponsesVO.MessageTemplateVO toTemplateVO(QqMessageTemplateEntity e) {
        return QqResponsesVO.MessageTemplateVO.builder()
                .id(e.getId())
                .name(e.getName())
                .messageTemplate(e.getMessageTemplate())
                .templateVariables(parseStringMap(e.getTemplateVariables()))
                .createdAt(e.getCreatedAt())
                .updatedAt(e.getUpdatedAt())
                .build();
    }

    private QqResponsesVO.ScheduledTaskVO toScheduledTaskVO(QqScheduledTaskEntity e) {
        List<Integer> botIds = taskMapper.selectBotIdsByTaskId(e.getId());
        List<QqResponsesVO.TaskGroupVO> groups = taskMapper.selectGroupsByTaskId(e.getId()).stream()
                .map(g -> new QqResponsesVO.TaskGroupVO(g.getBotId(), g.getGroupOpenid()))
                .toList();
        return QqResponsesVO.ScheduledTaskVO.builder()
                .id(e.getId())
                .name(e.getName())
                .message(e.getMessage())
                .frequency(e.getFrequency())
                .intervalValue(e.getIntervalValue())
                .runTime(e.getRunTime())
                .weekdays(parseWeekdays(e.getWeekdays()))
                .monthDay(e.getMonthDay())
                .isEnabled(e.getIsEnabled())
                .nextRunAt(e.getNextRunAt())
                .lastRunAt(e.getLastRunAt())
                .botIds(botIds)
                .groups(groups)
                .createdAt(e.getCreatedAt())
                .updatedAt(e.getUpdatedAt())
                .build();
    }
}
