package com.autox.poller.service.impl;

import com.autox.api.dto.XhsJobSubmitRequestDTO;
import com.autox.api.feign.XhsWorkerFeignClient;
import com.autox.api.vo.XhsJobStatusVO;
import com.autox.common.components.JsonComponent;
import com.autox.common.config.AutoXSecurityProperties;
import com.autox.common.constant.ApiPathConstants;
import com.autox.common.constant.XhsConstants;
import com.autox.common.enums.BrowserJobOperationEnum;
import com.autox.common.enums.BrowserJobStateEnum;
import com.autox.common.enums.ErrorCodeEnum;
import com.autox.common.enums.ListenModeEnum;
import com.autox.common.exception.BusinessException;
import com.autox.common.vo.PaginatedVO;
import com.autox.poller.constant.PollingConstants;
import com.autox.poller.entity.MonitoredUserEntity;
import com.autox.poller.entity.TweetEntity;
import com.autox.poller.entity.TweetScreenshotEntity;
import com.autox.poller.enums.ScreenshotStatusEnum;
import com.autox.poller.mapper.MonitoredUserMapper;
import com.autox.poller.mapper.TweetMapper;
import com.autox.poller.mapper.TweetScreenshotMapper;
import com.autox.poller.service.TweetService;
import com.autox.poller.vo.TweetVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 推文检索与原帖截图处理服务实现类
 * 原帖截图通过 OpenFeign 调用独立服务 xhs-worker 的 x_screenshot 能力获取验证后的 PNG，并落盘到本地存储
 */
@Slf4j
@Service
public class TweetServiceImpl implements TweetService {

    private final TweetMapper tweetMapper;
    private final MonitoredUserMapper monitoredUserMapper;
    private final TweetScreenshotMapper screenshotMapper;
    private final XhsWorkerFeignClient xhsWorkerFeignClient;
    private final AutoXSecurityProperties securityProperties;
    private final JsonComponent jsonComponent;

    public TweetServiceImpl(TweetMapper tweetMapper,
                            MonitoredUserMapper monitoredUserMapper,
                            TweetScreenshotMapper screenshotMapper,
                            XhsWorkerFeignClient xhsWorkerFeignClient,
                            AutoXSecurityProperties securityProperties,
                            JsonComponent jsonComponent) {
        this.tweetMapper = tweetMapper;
        this.monitoredUserMapper = monitoredUserMapper;
        this.screenshotMapper = screenshotMapper;
        this.xhsWorkerFeignClient = xhsWorkerFeignClient;
        this.securityProperties = securityProperties;
        this.jsonComponent = jsonComponent;
    }

    @Override
    public PaginatedVO<TweetVO> listTweets(int page,
                                           int pageSize,
                                           String tweetType,
                                           String search,
                                           Integer monitoredUserId,
                                           Instant postedAfter,
                                           Instant postedBefore) {
        LambdaQueryWrapper<TweetEntity> wrapper = new LambdaQueryWrapper<>();
        if (tweetType != null && !tweetType.isBlank()) {
            wrapper.eq(TweetEntity::getTweetType, tweetType.trim());
        }
        if (monitoredUserId != null) {
            wrapper.eq(TweetEntity::getMonitoredUserId, monitoredUserId);
        }
        if (search != null && !search.isBlank()) {
            wrapper.like(TweetEntity::getText, search.trim());
        }
        if (postedAfter != null) {
            wrapper.ge(TweetEntity::getPostedAt, postedAfter);
        }
        if (postedBefore != null) {
            wrapper.le(TweetEntity::getPostedAt, postedBefore);
        }
        wrapper.orderByDesc(TweetEntity::getPostedAt).orderByDesc(TweetEntity::getId);

        Page<TweetEntity> mpPage = tweetMapper.selectPage(new Page<>(page, pageSize), wrapper);
        List<TweetVO> vos = enrichTweetVOs(mpPage.getRecords());
        return PaginatedVO.of(vos, mpPage.getTotal(), page, pageSize);
    }

    @Override
    public TweetVO getByTweetId(String tweetId) {
        TweetEntity entity = getRequiredEntityByTweetId(tweetId);
        return enrichTweetVOs(List.of(entity)).get(0);
    }

    @Override
    public TweetEntity getRequiredEntityByTweetId(String tweetId) {
        TweetEntity entity = tweetMapper.selectByTweetId(tweetId);
        if (entity == null) {
            throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "未找到指定的推文: " + tweetId);
        }
        return entity;
    }

    @Override
    public TweetEntity getEntityByDbId(Long id) {
        return id == null ? null : tweetMapper.selectById(id);
    }

    @Override
    public List<TweetEntity> listEntitiesByDbIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Collections.emptyList();
        }
        return tweetMapper.selectBatchIds(ids);
    }

    @Override
    public List<TweetEntity> listRecentByMonitoredUser(Integer monitoredUserId, int limit) {
        return tweetMapper.selectRecentByMonitoredUser(monitoredUserId, limit);
    }

    @Override
    public List<TweetEntity> listByUsersAndTimeRange(List<Integer> monitoredUserIds,
                                                     String listenMode,
                                                     Instant fromAt,
                                                     Instant toAt,
                                                     int limit) {
        if (monitoredUserIds != null && monitoredUserIds.isEmpty()) {
            return Collections.emptyList();
        }
        LambdaQueryWrapper<TweetEntity> wrapper = new LambdaQueryWrapper<>();
        if (monitoredUserIds != null) {
            wrapper.in(TweetEntity::getMonitoredUserId, monitoredUserIds);
        }
        ListenModeEnum mode = ListenModeEnum.fromCode(listenMode);
        if (mode != ListenModeEnum.ALL) {
            wrapper.eq(TweetEntity::getTweetType, mode.getCode());
        }
        if (fromAt != null) {
            wrapper.ge(TweetEntity::getPostedAt, fromAt);
        }
        if (toAt != null) {
            wrapper.le(TweetEntity::getPostedAt, toAt);
        }
        wrapper.orderByAsc(TweetEntity::getPostedAt).orderByAsc(TweetEntity::getId);
        Page<TweetEntity> page = tweetMapper.selectPage(new Page<>(1, limit), wrapper);
        return page.getRecords();
    }

    @Override
    public Path getScreenshotFilePath(String tweetId) {
        TweetScreenshotEntity record = screenshotMapper.selectById(tweetId);
        if (record == null || !ScreenshotStatusEnum.SUCCEEDED.getCode().equals(record.getStatus())
                || record.getImagePath() == null) {
            throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "该推文尚未生成可用的原帖截图");
        }
        Path baseDir = Paths.get(securityProperties.getStorageRootDir(), PollingConstants.SCREENSHOT_SUB_DIR)
                .toAbsolutePath().normalize();
        Path resolved = baseDir.resolve(record.getImagePath()).normalize();
        if (!resolved.startsWith(baseDir) || !Files.exists(resolved)) {
            throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "原帖截图文件不存在");
        }
        return resolved;
    }

    @Override
    public TweetScreenshotEntity getScreenshotRecord(String tweetId) {
        return tweetId == null ? null : screenshotMapper.selectById(tweetId);
    }

    @Override
    public void enqueueScreenshotIfAbsent(TweetEntity tweet) {
        // 多个监听任务可能同时命中同一推文，由数据库唯一键保证只创建一次。
        screenshotMapper.insertPendingIfAbsent(newPendingScreenshot(tweet, Instant.now()));
    }

    private TweetScreenshotEntity newPendingScreenshot(TweetEntity tweet, Instant now) {
        String tweetId = tweet.getTweetId();
        MonitoredUserEntity user = monitoredUserMapper.selectById(tweet.getMonitoredUserId());
        String username = user != null ? user.getUsername() : "x";
        TweetScreenshotEntity record = new TweetScreenshotEntity();
        record.setTweetId(tweetId);
        record.setStatus(ScreenshotStatusEnum.PENDING.getCode());
        record.setAttempts(0);
        record.setNextAttemptAt(now);
        record.setAuthorUsername(username);
        record.setCanonicalUrl("https://x.com/" + username + "/status/" + tweetId);
        record.setCreatedAt(now);
        record.setUpdatedAt(now);
        return record;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TweetVO.TweetScreenshotVO enqueueOrRetryScreenshot(String tweetId) {
        TweetEntity tweet = getRequiredEntityByTweetId(tweetId);
        Instant now = Instant.now();

        TweetScreenshotEntity record = screenshotMapper.selectById(tweetId);
        if (record == null) {
            record = newPendingScreenshot(tweet, now);
            screenshotMapper.insert(record);
        } else if (!ScreenshotStatusEnum.RUNNING.getCode().equals(record.getStatus())) {
            record.setStatus(ScreenshotStatusEnum.PENDING.getCode());
            record.setAttempts(0);
            record.setNextAttemptAt(now);
            record.setLastError(null);
            record.setUpdatedAt(now);
            screenshotMapper.updateById(record);
        }
        return toScreenshotVO(record);
    }

    @Override
    public boolean processNextDueScreenshot() {
        Instant now = Instant.now();
        String leaseToken = UUID.randomUUID().toString().replace("-", "");
        TweetScreenshotEntity claimed = screenshotMapper.claimOneDueScreenshot(
                now, leaseToken, now.plusSeconds(120)
        );
        if (claimed == null) {
            return false;
        }

        try {
            TweetEntity tweet = tweetMapper.selectByTweetId(claimed.getTweetId());
            if (tweet == null) {
                screenshotMapper.deleteById(claimed.getTweetId());
                return true;
            }
            MonitoredUserEntity user = monitoredUserMapper.selectById(tweet.getMonitoredUserId());
            String username = user != null ? user.getUsername() : claimed.getAuthorUsername();

            String jobId = UUID.randomUUID().toString().replace("-", "");
            XhsJobStatusVO result = xhsWorkerFeignClient.submitJob(XhsJobSubmitRequestDTO.builder()
                    .jobId(jobId)
                    .adminId(XhsConstants.PUBLIC_BROWSER_ADMIN_ID)
                    .operation(BrowserJobOperationEnum.X_SCREENSHOT.getCode())
                    .syncWait(true)
                    .tweetId(tweet.getTweetId())
                    .username(username)
                    .expectedText(tweet.getText())
                    .expectedMediaCount(0)
                    .build());

            if (result != null && BrowserJobStateEnum.SUCCEEDED.getCode().equals(result.getState())) {
                byte[] pngBytes = xhsWorkerFeignClient.downloadScreenshot(jobId);
                if (pngBytes == null || pngBytes.length == 0) {
                    throw new IllegalStateException("执行器返回的原帖截图字节为空");
                }
                String relativePath = tweet.getTweetId() + "/" + UUID.randomUUID().toString().replace("-", "") + ".png";
                Path baseDir = Paths.get(securityProperties.getStorageRootDir(), PollingConstants.SCREENSHOT_SUB_DIR)
                        .toAbsolutePath().normalize();
                Path target = baseDir.resolve(relativePath).normalize();
                Files.createDirectories(target.getParent());
                Files.write(target, pngBytes);

                XhsJobStatusVO.ScreenshotResultMeta meta = result.getScreenshotMeta();
                claimed.setStatus(ScreenshotStatusEnum.SUCCEEDED.getCode());
                claimed.setImagePath(relativePath);
                claimed.setLastError(null);
                claimed.setLeaseToken(null);
                claimed.setLeaseUntil(null);
                claimed.setCapturedAt(meta != null && meta.getCapturedAt() != null ? meta.getCapturedAt() : Instant.now());
                claimed.setSha256(meta != null ? meta.getSha256() : null);
                claimed.setWidth(meta != null ? meta.getWidth() : null);
                claimed.setHeight(meta != null ? meta.getHeight() : null);
                claimed.setUpdatedAt(Instant.now());
                screenshotMapper.updateById(claimed);
            } else {
                String errMsg = result != null && result.getError() != null ? result.getError() : "原帖截图采集失败";
                handleScreenshotFailure(claimed, errMsg);
            }
        } catch (Exception ex) {
            log.debug("推文 {} 原帖截图采集暂未成功: {}", claimed.getTweetId(), ex.getMessage());
            handleScreenshotFailure(claimed, ex.getMessage());
        }
        return true;
    }

    private void handleScreenshotFailure(TweetScreenshotEntity claimed, String errorMessage) {
        int attempts = claimed.getAttempts() == null ? 1 : claimed.getAttempts();
        Instant now = Instant.now();
        claimed.setLeaseToken(null);
        claimed.setLeaseUntil(null);
        claimed.setLastError(errorMessage);
        if (attempts >= PollingConstants.SCREENSHOT_MAX_ATTEMPTS) {
            claimed.setStatus(ScreenshotStatusEnum.FAILED.getCode());
        } else {
            claimed.setStatus(ScreenshotStatusEnum.PENDING.getCode());
            claimed.setNextAttemptAt(now.plusSeconds(30L * attempts));
        }
        claimed.setUpdatedAt(now);
        screenshotMapper.updateById(claimed);
    }

    private List<TweetVO> enrichTweetVOs(List<TweetEntity> entities) {
        if (entities == null || entities.isEmpty()) {
            return Collections.emptyList();
        }
        List<Integer> userIds = entities.stream().map(TweetEntity::getMonitoredUserId).distinct().toList();
        Map<Integer, MonitoredUserEntity> userMap = new HashMap<>();
        for (MonitoredUserEntity u : monitoredUserMapper.selectBatchIds(userIds)) {
            userMap.put(u.getId(), u);
        }

        List<String> tweetIds = entities.stream().map(TweetEntity::getTweetId).toList();
        Map<String, TweetScreenshotEntity> screenshotMap = new HashMap<>();
        for (TweetScreenshotEntity s : screenshotMapper.selectByTweetIds(tweetIds)) {
            screenshotMap.put(s.getTweetId(), s);
        }

        return entities.stream().map(entity -> {
            MonitoredUserEntity user = userMap.get(entity.getMonitoredUserId());
            TweetScreenshotEntity shot = screenshotMap.get(entity.getTweetId());
            return TweetVO.builder()
                    .id(entity.getId())
                    .tweetId(entity.getTweetId())
                    .monitoredUserId(entity.getMonitoredUserId())
                    .username(user != null ? user.getUsername() : "")
                    .displayName(user != null ? user.getDisplayName() : "")
                    .authorId(entity.getAuthorId())
                    .tweetType(entity.getTweetType())
                    .text(entity.getText())
                    .lang(entity.getLang())
                    .conversationId(entity.getConversationId())
                    .postedAt(entity.getPostedAt())
                    .fetchedAt(entity.getFetchedAt())
                    .likeCount(entity.getLikeCount())
                    .retweetCount(entity.getRetweetCount())
                    .replyCount(entity.getReplyCount())
                    .quoteCount(entity.getQuoteCount())
                    .bookmarkCount(entity.getBookmarkCount())
                    .impressionCount(entity.getImpressionCount())
                    .entities(parseJsonNodeOrNull(entity.getEntities()))
                    .attachments(parseJsonNodeOrNull(entity.getAttachments()))
                    .referencedTweets(parseJsonNodeOrNull(entity.getReferencedTweets()))
                    .screenshot(shot != null ? toScreenshotVO(shot) : null)
                    .build();
        }).toList();
    }

    private Object parseJsonNodeOrNull(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        return jsonComponent.fromJson(json, Object.class);
    }

    private TweetVO.TweetScreenshotVO toScreenshotVO(TweetScreenshotEntity shot) {
        String imageUrl = ScreenshotStatusEnum.SUCCEEDED.getCode().equals(shot.getStatus())
                ? ApiPathConstants.API_V1_PREFIX + "/tweets/" + shot.getTweetId() + "/screenshot"
                : null;
        return TweetVO.TweetScreenshotVO.builder()
                .status(shot.getStatus())
                .attempts(shot.getAttempts())
                .lastError(shot.getLastError())
                .nextAttemptAt(shot.getNextAttemptAt())
                .capturedAt(shot.getCapturedAt())
                .authorUsername(shot.getAuthorUsername())
                .canonicalUrl(shot.getCanonicalUrl())
                .width(shot.getWidth())
                .height(shot.getHeight())
                .sha256(shot.getSha256())
                .imageUrl(imageUrl)
                .build();
    }
}
