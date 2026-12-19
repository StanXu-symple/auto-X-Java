package com.autox.poller.service.impl;

import com.autox.common.dto.IngestedTweetEventDTO;
import com.autox.common.dto.NewTweetsIngestedEvent;
import com.autox.common.enums.ErrorCodeEnum;
import com.autox.common.exception.BusinessException;
import com.autox.common.vo.PaginatedVO;
import com.autox.poller.components.XDataSourceClient;
import com.autox.poller.constant.PollingConstants;
import com.autox.poller.constant.TwscrapeConstants;
import com.autox.poller.exception.XQueryException;
import com.autox.poller.dto.MonitoredUserCreateDTO;
import com.autox.poller.dto.MonitoredUserUpdateDTO;
import com.autox.poller.entity.MonitoredUserEntity;
import com.autox.poller.entity.PollingLogEntity;
import com.autox.poller.entity.TweetEntity;
import com.autox.poller.entity.TweetScreenshotEntity;
import com.autox.poller.enums.MonitoredUserStatusEnum;
import com.autox.poller.enums.PollRunStatusEnum;
import com.autox.poller.enums.PollTriggerEnum;
import com.autox.poller.enums.ScreenshotStatusEnum;
import com.autox.poller.mapper.MonitoredUserMapper;
import com.autox.poller.mapper.PollingLogMapper;
import com.autox.poller.mapper.TweetMapper;
import com.autox.poller.mapper.TweetScreenshotMapper;
import com.autox.poller.service.AppSettingService;
import com.autox.poller.service.MonitoredUserService;
import com.autox.poller.service.XSourceCredentialService;
import com.autox.poller.vo.MonitoredUserVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executor;

import static com.autox.poller.config.PollerExecutorConfig.POLLER_TASK_EXECUTOR_BEAN;

/**
 * X 监听账号管理与动态轮询执行服务实现类
 *
 * 核心轮询算法说明：
 * 1. 动态周期计算：单账号配置的 pollIntervalSeconds 优先于全局默认轮询间隔，修改后下一次 tick 即时生效。
 * 2. 并发围栏（poll_generation）：当管理员执行暂停、恢复、归档或变更采集过滤条件时，递增 poll_generation；
 *    在途轮询线程写回进度前比对 generation，若已过期则放弃状态覆盖，防止并发脏写。
 * 3. 分页高水位安全推进：单次轮询最多拉取 MAX_PAGES_PER_POLL_RUN 页；若仍有 nextToken 未读完，
 *    将 paginationToken 与本轮 newestId 暂存，仅当所有分页补齐后才正式推进 lastTweetId，杜绝漏采中间推文。
 * 4. 幂等入库与下游分发：基于 tweets.tweet_id 唯一约束执行 ON CONFLICT DO NOTHING，仅针对真正新入库的推文
 *    创建原帖截图任务并通过 ApplicationEventPublisher 发布 NewTweetsIngestedEvent 领域事件，单向通知 AI 与 QQ 模块。
 */
@Slf4j
@Service
public class MonitoredUserServiceImpl implements MonitoredUserService {

    private final MonitoredUserMapper monitoredUserMapper;
    private final TweetMapper tweetMapper;
    private final PollingLogMapper pollingLogMapper;
    private final TweetScreenshotMapper screenshotMapper;
    private final AppSettingService appSettingService;
    private final XSourceCredentialService credentialService;
    private final ApplicationEventPublisher eventPublisher;
    private final Executor pollerExecutor;

    public MonitoredUserServiceImpl(MonitoredUserMapper monitoredUserMapper,
                                    TweetMapper tweetMapper,
                                    PollingLogMapper pollingLogMapper,
                                    TweetScreenshotMapper screenshotMapper,
                                    AppSettingService appSettingService,
                                    XSourceCredentialService credentialService,
                                    ApplicationEventPublisher eventPublisher,
                                    @Qualifier(POLLER_TASK_EXECUTOR_BEAN) Executor pollerExecutor) {
        this.monitoredUserMapper = monitoredUserMapper;
        this.tweetMapper = tweetMapper;
        this.pollingLogMapper = pollingLogMapper;
        this.screenshotMapper = screenshotMapper;
        this.appSettingService = appSettingService;
        this.credentialService = credentialService;
        this.eventPublisher = eventPublisher;
        this.pollerExecutor = pollerExecutor;
    }

    @Override
    public PaginatedVO<MonitoredUserVO> listUsers(int page, int pageSize, String search, Boolean isActive, Boolean archived) {
        LambdaQueryWrapper<MonitoredUserEntity> wrapper = new LambdaQueryWrapper<>();
        if (Boolean.TRUE.equals(archived)) {
            wrapper.isNotNull(MonitoredUserEntity::getArchivedAt);
        } else {
            wrapper.isNull(MonitoredUserEntity::getArchivedAt);
        }
        if (isActive != null) {
            wrapper.eq(MonitoredUserEntity::getIsActive, isActive);
        }
        if (search != null && !search.isBlank()) {
            String kw = search.trim().replaceFirst("^@", "");
            wrapper.and(w -> w.like(MonitoredUserEntity::getUsername, kw)
                    .or()
                    .like(MonitoredUserEntity::getDisplayName, kw));
        }
        wrapper.orderByDesc(MonitoredUserEntity::getCreatedAt);

        Page<MonitoredUserEntity> mpPage = monitoredUserMapper.selectPage(new Page<>(page, pageSize), wrapper);
        int globalInterval = appSettingService.getPollingSettings().getGlobalPollIntervalSeconds();
        List<MonitoredUserVO> vos = mpPage.getRecords().stream()
                .map(entity -> toVO(entity, globalInterval))
                .toList();
        return PaginatedVO.of(vos, mpPage.getTotal(), page, pageSize);
    }

    @Override
    public List<MonitoredUserEntity> listAllActiveOrPausedEntities() {
        return monitoredUserMapper.selectList(new LambdaQueryWrapper<MonitoredUserEntity>()
                .isNull(MonitoredUserEntity::getArchivedAt)
                .orderByAsc(MonitoredUserEntity::getId));
    }

    @Override
    public Map<Integer, MonitoredUserEntity> mapByIds(List<Integer> ids) {
        if (ids == null || ids.isEmpty()) {
            return Collections.emptyMap();
        }
        List<MonitoredUserEntity> list = monitoredUserMapper.selectBatchIds(ids);
        Map<Integer, MonitoredUserEntity> map = new HashMap<>();
        for (MonitoredUserEntity item : list) {
            map.put(item.getId(), item);
        }
        return map;
    }

    @Override
    public MonitoredUserVO getUserById(Integer id) {
        MonitoredUserEntity entity = getRequiredEntity(id);
        int globalInterval = appSettingService.getPollingSettings().getGlobalPollIntervalSeconds();
        return toVO(entity, globalInterval);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MonitoredUserVO createUser(MonitoredUserCreateDTO request) {
        String cleanUsername = normalizeUsername(request.getUsername());
        validatePollInterval(request.getPollIntervalSeconds());

        Instant now = Instant.now();
        MonitoredUserEntity existing = monitoredUserMapper.selectByUsername(cleanUsername);
        if (existing != null) {
            if (existing.getArchivedAt() == null) {
                throw new BusinessException(ErrorCodeEnum.CONFLICT, "监听账号 @" + cleanUsername + " 已存在");
            }
            // 重新激活已归档的同名账号
            existing.setArchivedAt(null);
            existing.setIsActive(Boolean.TRUE);
            existing.setStatus(MonitoredUserStatusEnum.ACTIVE.getCode());
            existing.setPollIntervalSeconds(request.getPollIntervalSeconds());
            existing.setIncludeReplies(Boolean.TRUE.equals(request.getIncludeReplies()));
            existing.setIncludeRetweets(Boolean.TRUE.equals(request.getIncludeRetweets()));
            existing.setInitialSyncDays(request.getInitialSyncDays() != null ? request.getInitialSyncDays() : 7);
            existing.setNextPollAt(now);
            existing.setLastError(null);
            existing.setConsecutiveFailures(0);
            existing.setPollGeneration((existing.getPollGeneration() == null ? 0L : existing.getPollGeneration()) + 1L);
            existing.setUpdatedAt(now);
            monitoredUserMapper.updateById(existing);
            return toVO(existing, appSettingService.getPollingSettings().getGlobalPollIntervalSeconds());
        }

        MonitoredUserEntity entity = new MonitoredUserEntity();
        entity.setUsername(cleanUsername);
        entity.setDisplayName(cleanUsername);
        entity.setIsActive(Boolean.TRUE);
        entity.setIncludeReplies(request.getIncludeReplies() == null || request.getIncludeReplies());
        entity.setIncludeRetweets(request.getIncludeRetweets() == null || request.getIncludeRetweets());
        entity.setInitialSyncDays(request.getInitialSyncDays() != null ? request.getInitialSyncDays() : 7);
        entity.setPollIntervalSeconds(request.getPollIntervalSeconds());
        entity.setStatus(MonitoredUserStatusEnum.ACTIVE.getCode());
        entity.setPollGeneration(1L);
        entity.setNextPollAt(now);
        entity.setConsecutiveFailures(0);
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        monitoredUserMapper.insert(entity);

        return toVO(entity, appSettingService.getPollingSettings().getGlobalPollIntervalSeconds());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MonitoredUserVO updateUser(Integer id, MonitoredUserUpdateDTO request) {
        MonitoredUserEntity entity = getRequiredEntity(id);
        validatePollInterval(request.getPollIntervalSeconds());

        entity.setPollIntervalSeconds(request.getPollIntervalSeconds());
        if (request.getIncludeReplies() != null) {
            entity.setIncludeReplies(request.getIncludeReplies());
        }
        if (request.getIncludeRetweets() != null) {
            entity.setIncludeRetweets(request.getIncludeRetweets());
        }
        entity.setPollGeneration((entity.getPollGeneration() == null ? 0L : entity.getPollGeneration()) + 1L);
        entity.setUpdatedAt(Instant.now());
        monitoredUserMapper.updateById(entity);

        return toVO(entity, appSettingService.getPollingSettings().getGlobalPollIntervalSeconds());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MonitoredUserVO pauseUser(Integer id) {
        MonitoredUserEntity entity = getRequiredEntity(id);
        entity.setIsActive(Boolean.FALSE);
        entity.setStatus(MonitoredUserStatusEnum.PAUSED.getCode());
        entity.setPollGeneration((entity.getPollGeneration() == null ? 0L : entity.getPollGeneration()) + 1L);
        entity.setUpdatedAt(Instant.now());
        monitoredUserMapper.updateById(entity);
        return toVO(entity, appSettingService.getPollingSettings().getGlobalPollIntervalSeconds());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MonitoredUserVO resumeUser(Integer id) {
        MonitoredUserEntity entity = getRequiredEntity(id);
        Instant now = Instant.now();
        entity.setIsActive(Boolean.TRUE);
        entity.setStatus(MonitoredUserStatusEnum.ACTIVE.getCode());
        entity.setNextPollAt(now);
        entity.setLastError(null);
        entity.setPollGeneration((entity.getPollGeneration() == null ? 0L : entity.getPollGeneration()) + 1L);
        entity.setUpdatedAt(now);
        monitoredUserMapper.updateById(entity);
        return toVO(entity, appSettingService.getPollingSettings().getGlobalPollIntervalSeconds());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> triggerImmediatePoll(Integer id) {
        MonitoredUserEntity entity = getRequiredEntity(id);
        if (entity.getArchivedAt() != null) {
            throw new BusinessException(ErrorCodeEnum.CONFLICT, "已归档账号无法执行轮询");
        }
        Instant now = Instant.now();
        entity.setManualPollToken(UUID.randomUUID().toString());
        entity.setNextPollAt(now);
        entity.setUpdatedAt(now);
        monitoredUserMapper.updateById(entity);

        // 异步提交立即轮询执行，不阻塞管理台 HTTP 响应
        MonitoredUserEntity snapshot = monitoredUserMapper.selectById(id);
        pollerExecutor.execute(() -> executePollForAccount(snapshot, PollTriggerEnum.MANUAL));

        return Map.of(
                "message", "已触发立即轮询任务",
                "user_id", entity.getId(),
                "scheduled_at", now.toString()
        );
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String deleteOrArchiveUser(Integer id) {
        MonitoredUserEntity entity = getRequiredEntity(id);
        long tweetCount = monitoredUserMapper.countTweetsByUserId(id);
        if (tweetCount > 0) {
            Instant now = Instant.now();
            entity.setIsActive(Boolean.FALSE);
            entity.setStatus(MonitoredUserStatusEnum.ARCHIVED.getCode());
            entity.setArchivedAt(now);
            entity.setPollGeneration((entity.getPollGeneration() == null ? 0L : entity.getPollGeneration()) + 1L);
            entity.setUpdatedAt(now);
            monitoredUserMapper.updateById(entity);
            return "账号已归档并停止采集（保留历史推文与文章引用）";
        }
        monitoredUserMapper.deleteById(id);
        return "监听账号已删除";
    }

    @Override
    public void executePollForAccount(MonitoredUserEntity account, PollTriggerEnum trigger) {
        if (account == null || account.getArchivedAt() != null) {
            return;
        }
        Long expectedGeneration = account.getPollGeneration();
        Instant startedAt = Instant.now();

        PollingLogEntity logRecord = new PollingLogEntity();
        logRecord.setMonitoredUserId(account.getId());
        logRecord.setTrigger(trigger.getCode());
        logRecord.setStatus(PollRunStatusEnum.RUNNING.getCode());
        logRecord.setWorkerId(Thread.currentThread().getName());
        logRecord.setStartedAt(startedAt);
        logRecord.setTweetsFetched(0);
        logRecord.setTweetsInserted(0);
        pollingLogMapper.insert(logRecord);

        int fetchedCount = 0;
        int insertedCount = 0;
        List<IngestedTweetEventDTO> newlyIngestedEvents = new ArrayList<>();

        try {
            XSourceCredentialService.ActiveXClientContext ctx = credentialService.resolveActiveClientContext();
            XDataSourceClient client = ctx.client();
            String credential = ctx.decryptedCredential();

            // 首次轮询先根据用户名解析 X 平台数字 UserId 与头像昵称
            if (account.getXUserId() == null || account.getXUserId().isBlank()
                    || account.getXUserId().startsWith(TwscrapeConstants.LEGACY_PREFIX)) {
                XDataSourceClient.ResolvedXUser resolved = client.resolveUserByUsername(credential, account.getUsername());
                account.setXUserId(resolved.getXUserId());
                if (resolved.getDisplayName() != null && !resolved.getDisplayName().isBlank()) {
                    account.setDisplayName(resolved.getDisplayName());
                }
                if (resolved.getAvatarUrl() != null) {
                    account.setAvatarUrl(resolved.getAvatarUrl());
                }
            }

            String sinceId = account.getPaginationToken() != null
                    ? account.getPaginationSinceId()
                    : account.getLastTweetId();
            Instant initialStartTime = null;
            if (sinceId == null && account.getInitialSyncDays() != null && account.getInitialSyncDays() > 0) {
                initialStartTime = startedAt.minus(Duration.ofDays(account.getInitialSyncDays()));
            }

            String nextToken = account.getPaginationToken();
            String highestIdInRun = account.getPaginationNewestId();
            int pagesRead = 0;
            Instant rateLimitResetAt = null;
            int lastHttpStatus = 200;

            while (pagesRead < PollingConstants.MAX_PAGES_PER_POLL_RUN) {
                XDataSourceClient.FetchedTweetPage page = client.fetchUserTimeline(
                        credential,
                        XDataSourceClient.TimelineFetchRequest.builder()
                                .xUserId(account.getXUserId())
                                .username(account.getUsername())
                                .sinceId(sinceId)
                                .startTime(initialStartTime)
                                .paginationToken(nextToken)
                                .includeReplies(Boolean.TRUE.equals(account.getIncludeReplies()))
                                .includeRetweets(Boolean.TRUE.equals(account.getIncludeRetweets()))
                                .maxResults(PollingConstants.PAGE_FETCH_MAX_RESULTS)
                                .build()
                );
                pagesRead++;
                lastHttpStatus = page.getHttpStatus();
                rateLimitResetAt = page.getRateLimitResetAt();

                if (lastHttpStatus == 429) {
                    finishRateLimited(account, expectedGeneration, logRecord, startedAt, fetchedCount, insertedCount, rateLimitResetAt);
                    dispatchDownstreamHandlers(newlyIngestedEvents);
                    return;
                }

                if (page.getNewestId() != null && (highestIdInRun == null || compareSnowflakeId(page.getNewestId(), highestIdInRun) > 0)) {
                    highestIdInRun = page.getNewestId();
                }

                List<XDataSourceClient.FetchedTweetItem> items = page.getTweets();
                if (items != null && !items.isEmpty()) {
                    fetchedCount += items.size();
                    for (XDataSourceClient.FetchedTweetItem item : items) {
                        if (highestIdInRun == null || compareSnowflakeId(item.getTweetId(), highestIdInRun) > 0) {
                            highestIdInRun = item.getTweetId();
                        }
                        TweetEntity tweetEntity = buildTweetEntity(account.getId(), item);
                        int affected = tweetMapper.insertTweetIdempotent(tweetEntity);
                        if (affected > 0) {
                            insertedCount++;
                            enqueueScreenshotForTweet(account.getUsername(), tweetEntity);
                            newlyIngestedEvents.add(IngestedTweetEventDTO.builder()
                                    .tweetDbId(tweetEntity.getId())
                                    .tweetId(tweetEntity.getTweetId())
                                    .monitoredUserId(account.getId())
                                    .username(account.getUsername())
                                    .displayName(account.getDisplayName())
                                    .tweetType(tweetEntity.getTweetType())
                                    .text(tweetEntity.getText())
                                    .postedAt(tweetEntity.getPostedAt())
                                    .build());
                        }
                    }
                }

                nextToken = page.getNextToken();
                if (nextToken == null || nextToken.isBlank()) {
                    break;
                }
            }

            // 检查 poll_generation 围栏，避免覆盖管理员在轮询期间做出的暂停/归档指令
            MonitoredUserEntity latestInDb = monitoredUserMapper.selectById(account.getId());
            if (latestInDb != null && expectedGeneration != null && expectedGeneration.equals(latestInDb.getPollGeneration())) {
                Instant finishedAt = Instant.now();
                int effectiveInterval = resolveEffectiveInterval(latestInDb);
                latestInDb.setXUserId(account.getXUserId());
                latestInDb.setDisplayName(account.getDisplayName());
                latestInDb.setAvatarUrl(account.getAvatarUrl());
                latestInDb.setLastPolledAt(finishedAt);
                latestInDb.setLastError(null);
                latestInDb.setConsecutiveFailures(0);
                latestInDb.setManualPollToken(null);
                latestInDb.setStatus(Boolean.TRUE.equals(latestInDb.getIsActive())
                        ? MonitoredUserStatusEnum.ACTIVE.getCode()
                        : MonitoredUserStatusEnum.PAUSED.getCode());

                if (nextToken != null && !nextToken.isBlank()) {
                    // 尚有未读完分页：保留游标断点并尽快继续下一轮补齐，暂不推进 lastTweetId
                    latestInDb.setPaginationToken(nextToken);
                    latestInDb.setPaginationSinceId(sinceId);
                    latestInDb.setPaginationNewestId(highestIdInRun);
                    latestInDb.setNextPollAt(finishedAt.plusSeconds(5));
                } else {
                    // 全部分页读取完毕：安全推进高水位线 lastTweetId 并清理临时游标
                    if (highestIdInRun != null) {
                        latestInDb.setLastTweetId(highestIdInRun);
                    }
                    latestInDb.setPaginationToken(null);
                    latestInDb.setPaginationSinceId(null);
                    latestInDb.setPaginationNewestId(null);
                    latestInDb.setNextPollAt(finishedAt.plusSeconds(effectiveInterval));
                }
                latestInDb.setUpdatedAt(finishedAt);
                monitoredUserMapper.updateById(latestInDb);
            }

            Instant finishedAt = Instant.now();
            logRecord.setStatus(nextToken != null && !nextToken.isBlank()
                    ? PollRunStatusEnum.PARTIAL.getCode()
                    : PollRunStatusEnum.SUCCESS.getCode());
            logRecord.setFinishedAt(finishedAt);
            logRecord.setDurationMs((int) Duration.between(startedAt, finishedAt).toMillis());
            logRecord.setTweetsFetched(fetchedCount);
            logRecord.setTweetsInserted(insertedCount);
            logRecord.setHttpStatus(lastHttpStatus);
            pollingLogMapper.updateById(logRecord);

            dispatchDownstreamHandlers(newlyIngestedEvents);
        } catch (Exception ex) {
            if (ex instanceof XQueryException query) {
                if (query.getErrorCode() == ErrorCodeEnum.RATE_LIMITED) {
                    finishRateLimited(account, expectedGeneration, logRecord, startedAt, fetchedCount, insertedCount, query.getResetAt());
                    dispatchDownstreamHandlers(newlyIngestedEvents);
                    return;
                }
                logRecord.setHttpStatus(query.getHttpStatus());
            }
            log.warn("账号 @{} 轮询执行失败: {}", account.getUsername(), ex.getMessage());
            Instant finishedAt = Instant.now();
            MonitoredUserEntity latestInDb = monitoredUserMapper.selectById(account.getId());
            if (latestInDb != null && expectedGeneration != null && expectedGeneration.equals(latestInDb.getPollGeneration())) {
                int failures = (latestInDb.getConsecutiveFailures() == null ? 0 : latestInDb.getConsecutiveFailures()) + 1;
                int baseInterval = resolveEffectiveInterval(latestInDb);
                long backoffSeconds = Math.min((long) baseInterval * (1L << Math.min(failures - 1, 4)), 3600L);
                latestInDb.setConsecutiveFailures(failures);
                latestInDb.setLastError(ex.getMessage());
                latestInDb.setStatus(MonitoredUserStatusEnum.ERROR.getCode());
                latestInDb.setNextPollAt(finishedAt.plusSeconds(backoffSeconds));
                latestInDb.setUpdatedAt(finishedAt);
                monitoredUserMapper.updateById(latestInDb);
            }
            logRecord.setStatus(PollRunStatusEnum.FAILED.getCode());
            logRecord.setFinishedAt(finishedAt);
            logRecord.setDurationMs((int) Duration.between(startedAt, finishedAt).toMillis());
            logRecord.setTweetsFetched(fetchedCount);
            logRecord.setTweetsInserted(insertedCount);
            logRecord.setErrorMessage(ex.getMessage());
            pollingLogMapper.updateById(logRecord);

            dispatchDownstreamHandlers(newlyIngestedEvents);
        }
    }

    private void finishRateLimited(MonitoredUserEntity account,
                                   Long expectedGeneration,
                                   PollingLogEntity logRecord,
                                   Instant startedAt,
                                   int fetchedCount,
                                   int insertedCount,
                                   Instant resetAt) {
        Instant finishedAt = Instant.now();
        Instant targetNext = resetAt != null && resetAt.isAfter(finishedAt)
                ? resetAt.plusSeconds(3)
                : finishedAt.plusSeconds(300);

        MonitoredUserEntity latestInDb = monitoredUserMapper.selectById(account.getId());
        if (latestInDb != null && expectedGeneration != null && expectedGeneration.equals(latestInDb.getPollGeneration())) {
            latestInDb.setStatus(MonitoredUserStatusEnum.RATE_LIMITED.getCode());
            latestInDb.setLastError("X API 触发 429 速率限制，将在窗口重置后自动恢复");
            latestInDb.setNextPollAt(targetNext);
            latestInDb.setUpdatedAt(finishedAt);
            monitoredUserMapper.updateById(latestInDb);
        }

        logRecord.setStatus(PollRunStatusEnum.FAILED.getCode());
        logRecord.setFinishedAt(finishedAt);
        logRecord.setDurationMs((int) Duration.between(startedAt, finishedAt).toMillis());
        logRecord.setTweetsFetched(fetchedCount);
        logRecord.setTweetsInserted(insertedCount);
        logRecord.setHttpStatus(429);
        logRecord.setRateLimitResetAt(targetNext);
        logRecord.setErrorMessage("HTTP 429 Too Many Requests");
        pollingLogMapper.updateById(logRecord);
    }

    private void dispatchDownstreamHandlers(List<IngestedTweetEventDTO> newlyIngestedEvents) {
        if (newlyIngestedEvents == null || newlyIngestedEvents.isEmpty()) {
            return;
        }
        try {
            eventPublisher.publishEvent(new NewTweetsIngestedEvent(newlyIngestedEvents));
        } catch (Exception ex) {
            log.error("发布新推文入库领域事件异常: count={}", newlyIngestedEvents.size(), ex);
        }
    }

    private void enqueueScreenshotForTweet(String username, TweetEntity tweet) {
        Instant now = Instant.now();
        TweetScreenshotEntity screenshot = new TweetScreenshotEntity();
        screenshot.setTweetId(tweet.getTweetId());
        screenshot.setStatus(ScreenshotStatusEnum.PENDING.getCode());
        screenshot.setAttempts(0);
        screenshot.setNextAttemptAt(now);
        screenshot.setAuthorUsername(username);
        screenshot.setCanonicalUrl("https://x.com/" + username + "/status/" + tweet.getTweetId());
        screenshot.setCreatedAt(now);
        screenshot.setUpdatedAt(now);
        screenshotMapper.insertPendingIfAbsent(screenshot);
    }

    private TweetEntity buildTweetEntity(Integer monitoredUserId, XDataSourceClient.FetchedTweetItem item) {
        TweetEntity entity = new TweetEntity();
        entity.setTweetId(item.getTweetId());
        entity.setMonitoredUserId(monitoredUserId);
        entity.setAuthorId(item.getAuthorId());
        entity.setText(item.getText());
        entity.setTweetType(item.getTweetType());
        entity.setLang(item.getLang());
        entity.setConversationId(item.getConversationId());
        entity.setPostedAt(item.getPostedAt() != null ? item.getPostedAt() : Instant.now());
        entity.setLikeCount(item.getLikeCount());
        entity.setRetweetCount(item.getRetweetCount());
        entity.setReplyCount(item.getReplyCount());
        entity.setQuoteCount(item.getQuoteCount());
        entity.setBookmarkCount(item.getBookmarkCount());
        entity.setImpressionCount(item.getImpressionCount());
        entity.setEntities(item.getEntitiesJson());
        entity.setAttachments(item.getAttachmentsJson());
        entity.setReferencedTweets(item.getReferencedTweetsJson());
        entity.setRawPayload(item.getRawPayloadJson());
        entity.setFetchedAt(Instant.now());
        return entity;
    }

    private int compareSnowflakeId(String a, String b) {
        if (a == null) {
            return -1;
        }
        if (b == null) {
            return 1;
        }
        if (a.length() != b.length()) {
            return Integer.compare(a.length(), b.length());
        }
        return a.compareTo(b);
    }

    private int resolveEffectiveInterval(MonitoredUserEntity entity) {
        if (entity.getPollIntervalSeconds() != null && entity.getPollIntervalSeconds() >= PollingConstants.MIN_POLL_INTERVAL_SECONDS) {
            return entity.getPollIntervalSeconds();
        }
        return appSettingService.getPollingSettings().getGlobalPollIntervalSeconds();
    }

    private MonitoredUserEntity getRequiredEntity(Integer id) {
        MonitoredUserEntity entity = monitoredUserMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "监听账号不存在: id=" + id);
        }
        return entity;
    }

    private String normalizeUsername(String username) {
        String clean = username == null ? "" : username.trim().replaceFirst("^@", "");
        if (!clean.matches("^[A-Za-z0-9_]{1,32}$")) {
            throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "X 用户名仅支持字母、数字与下划线（无需输入 @）");
        }
        return clean.toLowerCase();
    }

    private void validatePollInterval(Integer intervalSeconds) {
        if (intervalSeconds == null) {
            return;
        }
        if (intervalSeconds < PollingConstants.MIN_POLL_INTERVAL_SECONDS
                || intervalSeconds > PollingConstants.MAX_POLL_INTERVAL_SECONDS) {
            throw new BusinessException(
                    ErrorCodeEnum.UNPROCESSABLE_ENTITY,
                    "单账号轮询周期需在 " + PollingConstants.MIN_POLL_INTERVAL_SECONDS
                            + " 至 " + PollingConstants.MAX_POLL_INTERVAL_SECONDS + " 秒之间"
            );
        }
    }

    private MonitoredUserVO toVO(MonitoredUserEntity entity, int globalInterval) {
        int effective = entity.getPollIntervalSeconds() != null ? entity.getPollIntervalSeconds() : globalInterval;
        long count = monitoredUserMapper.countTweetsByUserId(entity.getId());
        String displayStatus = entity.getStatus();
        if (!Boolean.TRUE.equals(entity.getIsActive()) && entity.getArchivedAt() == null) {
            displayStatus = MonitoredUserStatusEnum.PAUSED.getCode();
        } else if (MonitoredUserStatusEnum.IDLE.getCode().equals(displayStatus)) {
            displayStatus = MonitoredUserStatusEnum.ACTIVE.getCode();
        }
        return MonitoredUserVO.builder()
                .id(entity.getId())
                .username(entity.getUsername())
                .xUserId(entity.getXUserId())
                .displayName(entity.getDisplayName() != null ? entity.getDisplayName() : entity.getUsername())
                .avatarUrl(entity.getAvatarUrl())
                .isActive(entity.getIsActive())
                .pollIntervalSeconds(entity.getPollIntervalSeconds())
                .effectivePollIntervalSeconds(effective)
                .includeReplies(entity.getIncludeReplies())
                .includeRetweets(entity.getIncludeRetweets())
                .initialSyncDays(entity.getInitialSyncDays())
                .archivedAt(entity.getArchivedAt())
                .lastPolledAt(entity.getLastPolledAt())
                .nextPollAt(entity.getNextPollAt())
                .lastTweetId(entity.getLastTweetId())
                .status(displayStatus)
                .lastError(entity.getLastError())
                .consecutiveFailures(entity.getConsecutiveFailures() == null ? 0 : entity.getConsecutiveFailures())
                .tweetCount(count)
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }
}
