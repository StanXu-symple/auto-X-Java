package com.autox.ai.service.impl;

import com.autox.ai.constant.AiConstants;
import com.autox.ai.dto.AiRequestsDTO;
import com.autox.ai.entity.AiDraftEntity;
import com.autox.ai.entity.AiPublishDispatchEntity;
import com.autox.ai.entity.ArticlePublishAttemptEntity;
import com.autox.ai.entity.XhsMainEntities;
import com.autox.ai.enums.AiEnums.ArticlePublishStatusEnum;
import com.autox.ai.enums.AiEnums.ArticleSourceEnum;
import com.autox.ai.enums.AiEnums.DispatchStatusEnum;
import com.autox.ai.enums.AiEnums.ReconciliationDecisionEnum;
import com.autox.ai.mapper.AiDraftArticleMapper;
import com.autox.ai.mapper.ArticlePublishMapper;
import com.autox.ai.mapper.XhsMainFacadeMapper;
import com.autox.ai.service.ArticlePublishService;
import com.autox.ai.vo.AiResponsesVO;
import com.autox.api.dto.XhsJobSubmitRequestDTO;
import com.autox.api.feign.XhsWorkerFeignClient;
import com.autox.api.vo.XhsJobStatusVO;
import com.autox.api.vo.XhsVerificationVO;
import com.autox.api.vo.XhsWorkerStatusVO;
import com.autox.common.components.CredentialCipherComponent;
import com.autox.common.components.JsonComponent;
import com.autox.common.config.AutoXSecurityProperties;
import com.autox.common.constant.CommonConstants;
import com.autox.common.constant.XhsConstants;
import com.autox.common.enums.BrowserJobOperationEnum;
import com.autox.common.enums.BrowserJobStateEnum;
import com.autox.common.enums.ErrorCodeEnum;
import com.autox.common.enums.PublishChannelEnum;
import com.autox.common.exception.BusinessException;
import com.autox.common.vo.PaginatedVO;
import com.autox.poller.entity.MonitoredUserEntity;
import com.autox.poller.entity.TweetEntity;
import com.autox.poller.entity.TweetScreenshotEntity;
import com.autox.poller.enums.ScreenshotStatusEnum;
import com.autox.poller.service.MonitoredUserService;
import com.autox.poller.service.TweetService;
import com.autox.qq.service.QqChannelService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;
import java.nio.charset.StandardCharsets;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 文章管理、多渠道发布与小红书异步对账核心服务实现类
 *
 * 核心防重复发布与权威结果回传设计：
 * 1. 自动发布小红书前先在 ai_publish_dispatches 中持久化固定的 32 位十六进制 xhs_job_id，随后通过 OpenFeign 提交给 xhs-worker；
 * 2. xhs-worker 执行完毕后先将结果写入共享 PostgreSQL 的 browser_job_results，再回调 /api/v1/internal/xhs/jobs/{jobId}/completion；
 * 3. 本服务不盲信网络回调体，始终从 browser_job_results 读取权威状态：若为点击前明确失败（failure_confirmed=true）则标记 failed 允许重试，
 *    若为点击后网络中断或异常导致状态不明（uncertain）则进入“结果待核对”保护态，防止盲目重试重复发笔记，直至管理员人工对账。
 */
@Slf4j
@Service
public class ArticlePublishServiceImpl implements ArticlePublishService {

    private final AiDraftArticleMapper draftMapper;
    private final ArticlePublishMapper publishMapper;
    private final XhsMainFacadeMapper xhsFacadeMapper;
    private final TweetService tweetService;
    private final MonitoredUserService monitoredUserService;
    private final QqChannelService qqChannelService;
    private final XhsWorkerFeignClient xhsWorkerFeignClient;
    private final CredentialCipherComponent cipherComponent;
    private final AutoXSecurityProperties securityProperties;
    private final JsonComponent jsonComponent;
    private final TransactionOperations transactions;

    public ArticlePublishServiceImpl(AiDraftArticleMapper draftMapper,
                                     ArticlePublishMapper publishMapper,
                                     XhsMainFacadeMapper xhsFacadeMapper,
                                     TweetService tweetService,
                                     MonitoredUserService monitoredUserService,
                                     QqChannelService qqChannelService,
                                     XhsWorkerFeignClient xhsWorkerFeignClient,
                                     CredentialCipherComponent cipherComponent,
                                     AutoXSecurityProperties securityProperties,
                                     JsonComponent jsonComponent,
                                     TransactionOperations transactions) {
        this.draftMapper = draftMapper;
        this.publishMapper = publishMapper;
        this.xhsFacadeMapper = xhsFacadeMapper;
        this.tweetService = tweetService;
        this.monitoredUserService = monitoredUserService;
        this.qqChannelService = qqChannelService;
        this.xhsWorkerFeignClient = xhsWorkerFeignClient;
        this.cipherComponent = cipherComponent;
        this.securityProperties = securityProperties;
        this.jsonComponent = jsonComponent;
        this.transactions = transactions;
    }

    @Override
    public PaginatedVO<AiResponsesVO.ArticleVO> listArticles(int page,
                                                             int pageSize,
                                                             String keyword,
                                                             String articleSource,
                                                             String publishStatus) {
        LambdaQueryWrapper<AiDraftEntity> wrapper = new LambdaQueryWrapper<>();
        if (articleSource != null && !articleSource.isBlank()) {
            wrapper.eq(AiDraftEntity::getArticleSource, articleSource.trim());
        }
        if (publishStatus != null && !publishStatus.isBlank()) {
            wrapper.eq(AiDraftEntity::getPublishStatus, publishStatus.trim());
        }
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like(AiDraftEntity::getTitle, kw)
                    .or()
                    .like(AiDraftEntity::getContent, kw));
        }
        wrapper.orderByDesc(AiDraftEntity::getUpdatedAt).orderByDesc(AiDraftEntity::getId);

        Page<AiDraftEntity> mpPage = draftMapper.selectPage(new Page<>(page, pageSize), wrapper);
        List<AiResponsesVO.ArticleVO> items = enrichArticleVOs(mpPage.getRecords());
        return PaginatedVO.of(items, mpPage.getTotal(), page, pageSize);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AiResponsesVO.ArticleVO createUserArticle(AiRequestsDTO.ArticleCreateDTO request) {
        Instant now = Instant.now();
        AiDraftEntity entity = new AiDraftEntity();
        entity.setArticleSource(ArticleSourceEnum.USER.getCode());
        entity.setTitle(request.getTitle().trim());
        entity.setContent(request.getContent());
        entity.setExcerpt(request.getExcerpt());
        entity.setImages(jsonComponent.toJson(request.getImages() != null ? request.getImages() : Collections.emptyList()));
        entity.setPublishStatus(ArticlePublishStatusEnum.UNPUBLISHED.getCode());
        entity.setRevision(1);
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        draftMapper.insertDraftWithJson(entity);
        return enrichArticleVOs(List.of(entity)).get(0);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AiResponsesVO.ArticleVO updateArticle(Long id, AiRequestsDTO.ArticleUpdateDTO request) {
        AiDraftEntity entity = getRequiredArticle(id);
        if (request.getRevision() != null && !request.getRevision().equals(entity.getRevision())) {
            throw new BusinessException(ErrorCodeEnum.CONFLICT, "文章已被其他操作更新，请刷新页面后重试");
        }
        if (request.getTitle() != null && !request.getTitle().isBlank()) {
            entity.setTitle(request.getTitle().trim());
        }
        if (request.getContent() != null) {
            entity.setContent(request.getContent());
        }
        if (request.getExcerpt() != null) {
            entity.setExcerpt(request.getExcerpt());
        }
        if (request.getImages() != null) {
            entity.setImages(jsonComponent.toJson(request.getImages()));
        }
        if (request.getIncludeSourceScreenshot() != null) {
            Map<String, Object> meta = new LinkedHashMap<>(jsonComponent.toMapOrEmpty(entity.getMetadata()));
            meta.put(AiConstants.INCLUDE_SOURCE_SCREENSHOT, request.getIncludeSourceScreenshot());
            entity.setMetadata(jsonComponent.toJson(meta));
        }
        entity.setUpdatedAt(Instant.now());
        int affected = draftMapper.updateDraftOptimistic(entity);
        if (affected <= 0) {
            throw new BusinessException(ErrorCodeEnum.CONFLICT, "文章乐观锁校验失败，请刷新后重试");
        }
        return enrichArticleVOs(List.of(draftMapper.selectById(id))).get(0);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteArticle(Long id) {
        draftMapper.deleteById(id);
    }

    @Override
    public Map<String, Object> uploadArticleImages(Integer adminId, List<MultipartFile> files) {
        return saveUploadedImagesToSubDir(adminId, files, AiConstants.ARTICLE_IMAGE_SUB_DIR);
    }

    @Override
    public Path resolveArticleImagePath(String relativePath) {
        if (relativePath == null || relativePath.isBlank() || relativePath.contains("..")) {
            throw new BusinessException(ErrorCodeEnum.BAD_REQUEST, "图片路径不合法");
        }
        Path baseDir = Paths.get(securityProperties.getStorageRootDir(), AiConstants.ARTICLE_IMAGE_SUB_DIR)
                .toAbsolutePath().normalize();
        Path resolved = baseDir.resolve(relativePath).normalize();
        if (!resolved.startsWith(baseDir) || !Files.exists(resolved)) {
            throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "文章图片素材不存在");
        }
        return resolved;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AiResponsesVO.ArticlePublishResultVO publishArticleManually(Integer adminId,
                                                                       Long articleId,
                                                                       AiRequestsDTO.ArticlePublishDTO request) {
        AiDraftEntity article = getRequiredArticle(articleId);
        PublishChannelEnum channel = PublishChannelEnum.fromCode(request.getChannel());
        Instant now = Instant.now();
        String attemptId = UUID.randomUUID().toString();

        if (channel == PublishChannelEnum.QQ) {
            List<Long> deliveryIds = qqChannelService.enqueueArticlePublishDeliveries(
                    article.getId(), attemptId, request.getBotId(), request.getGroupOpenids(),
                    article.getTitle(), article.getContent()
            );
            ArticlePublishAttemptEntity attempt = new ArticlePublishAttemptEntity();
            attempt.setAttemptId(attemptId);
            attempt.setArticleId(article.getId());
            attempt.setChannel(PublishChannelEnum.QQ.getCode());
            attempt.setStatus(ArticlePublishStatusEnum.QUEUED.getCode());
            attempt.setTargetSummary("QQ 群投递 (" + deliveryIds.size() + " 个群)");
            attempt.setDeliveryCount(deliveryIds.size());
            attempt.setStartedAt(now);
            attempt.setCreatedAt(now);
            attempt.setUpdatedAt(now);
            publishMapper.insertPublishAttempt(attempt);

            article.setPublishStatus(ArticlePublishStatusEnum.PUBLISHED.getCode());
            article.setPublishChannel(PublishChannelEnum.QQ.getCode());
            article.setPublishAttemptId(attemptId);
            article.setPublishError(null);
            article.setPublishedAt(now);
            article.setUpdatedAt(now);
            draftMapper.updatePublishState(article);

            attempt.setStatus(ArticlePublishStatusEnum.PUBLISHED.getCode());
            attempt.setCompletedAt(now);
            publishMapper.updatePublishAttempt(attempt);

            return AiResponsesVO.ArticlePublishResultVO.builder()
                    .message("已加入 QQ 群推送队列")
                    .channel(PublishChannelEnum.QQ.getCode())
                    .publishStatus(ArticlePublishStatusEnum.PUBLISHED.getCode())
                    .deliveryIds(deliveryIds)
                    .build();
        }

        // 小红书同步手动发布
        ensureXhsCredentialExists(adminId);
        List<XhsJobSubmitRequestDTO.EncodedImageFileDTO> encodedImages = collectArticleEncodedImages(article);
        if (encodedImages.isEmpty()) {
            throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "小红书图文发布至少需要上传 1 张配图或勾选原帖截图");
        }
        String xhsTitle = trimToMax(article.getTitle(), XhsConstants.NOTE_TITLE_MAX_LENGTH);
        String xhsContent = trimToMax(article.getContent(), XhsConstants.NOTE_CONTENT_MAX_LENGTH);
        String xhsJobId = UUID.randomUUID().toString().replace("-", "");

        ArticlePublishAttemptEntity attempt = new ArticlePublishAttemptEntity();
        attempt.setAttemptId(attemptId);
        attempt.setArticleId(article.getId());
        attempt.setChannel(PublishChannelEnum.XHS.getCode());
        attempt.setStatus(ArticlePublishStatusEnum.QUEUED.getCode());
        attempt.setTargetSummary("小红书图文手动发布");
        attempt.setDeliveryCount(1);
        attempt.setStartedAt(now);
        attempt.setCreatedAt(now);
        attempt.setUpdatedAt(now);
        publishMapper.insertPublishAttempt(attempt);

        XhsJobStatusVO workerResult = xhsWorkerFeignClient.submitJob(XhsJobSubmitRequestDTO.builder()
                .jobId(xhsJobId)
                .adminId(adminId)
                .operation(BrowserJobOperationEnum.POST.getCode())
                .syncWait(true)
                .title(xhsTitle)
                .content(xhsContent)
                .images(encodedImages)
                .build());

        Instant endAt = Instant.now();
        if (workerResult != null && BrowserJobStateEnum.SUCCEEDED.getCode().equals(workerResult.getState())) {
            attempt.setStatus(ArticlePublishStatusEnum.PUBLISHED.getCode());
            attempt.setPublishedUrl(workerResult.getPublishedUrl());
            attempt.setCompletedAt(endAt);
            attempt.setUpdatedAt(endAt);
            publishMapper.updatePublishAttempt(attempt);

            article.setPublishStatus(ArticlePublishStatusEnum.PUBLISHED.getCode());
            article.setPublishChannel(PublishChannelEnum.XHS.getCode());
            article.setPublishAttemptId(attemptId);
            article.setPublishError(null);
            article.setPublishedAt(endAt);
            article.setUpdatedAt(endAt);
            draftMapper.updatePublishState(article);

            return AiResponsesVO.ArticlePublishResultVO.builder()
                    .message("小红书笔记发布成功")
                    .channel(PublishChannelEnum.XHS.getCode())
                    .publishStatus(ArticlePublishStatusEnum.PUBLISHED.getCode())
                    .deliveryIds(Collections.emptyList())
                    .build();
        }

        String errMsg = workerResult != null && workerResult.getError() != null
                ? workerResult.getError()
                : "小红书发布未成功";
        attempt.setStatus(ArticlePublishStatusEnum.FAILED.getCode());
        attempt.setError(errMsg);
        attempt.setCompletedAt(endAt);
        attempt.setUpdatedAt(endAt);
        publishMapper.updatePublishAttempt(attempt);

        article.setPublishStatus(ArticlePublishStatusEnum.FAILED.getCode());
        article.setPublishChannel(PublishChannelEnum.XHS.getCode());
        article.setPublishAttemptId(attemptId);
        article.setPublishError(errMsg);
        article.setUpdatedAt(endAt);
        draftMapper.updatePublishState(article);
        throw new BusinessException(ErrorCodeEnum.UPSTREAM_ERROR, errMsg);
    }

    @Override
    public PaginatedVO<AiResponsesVO.ArticlePublishHistoryVO> listArticlePublishHistory(Long articleId, int page, int pageSize) {
        getRequiredArticle(articleId);
        int offset = Math.max(0, (page - 1) * pageSize);
        List<ArticlePublishAttemptEntity> rows = publishMapper.selectAttemptsByArticle(articleId, offset, pageSize);
        long total = publishMapper.countAttemptsByArticle(articleId);
        List<AiResponsesVO.ArticlePublishHistoryVO> items = rows.stream().map(a ->
                AiResponsesVO.ArticlePublishHistoryVO.builder()
                        .attemptId(a.getAttemptId())
                        .channel(a.getChannel())
                        .status(a.getStatus())
                        .targetSummary(a.getTargetSummary())
                        .deliveryCount(a.getDeliveryCount())
                        .error(a.getError())
                        .reconciliationResult(a.getReconciliationResult())
                        .reconciliationNote(a.getReconciliationNote())
                        .publishedUrl(a.getPublishedUrl())
                        .reconciledAt(a.getReconciledAt())
                        .reconciledByAdminId(a.getReconciledByAdminId())
                        .startedAt(a.getStartedAt())
                        .completedAt(a.getCompletedAt())
                        .createdAt(a.getCreatedAt())
                        .build()
        ).toList();
        return PaginatedVO.of(items, total, page, pageSize);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AiResponsesVO.AutoPublishDispatchVO retryAutoPublishDispatch(Long dispatchId) {
        AiPublishDispatchEntity disp = publishMapper.selectById(dispatchId);
        if (disp == null) {
            throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "自动发布分发记录不存在");
        }
        if (PublishChannelEnum.QQ.getCode().equals(disp.getChannel()) && disp.getArticlePublishAttemptId() != null) {
            throw new BusinessException(ErrorCodeEnum.CONFLICT, "该分发已进入 QQ 队列，请在投递记录中核对结果");
        }
        if (DispatchStatusEnum.UNCERTAIN.getCode().equals(disp.getStatus())) {
            throw new BusinessException(ErrorCodeEnum.CONFLICT, "结果待核对状态禁止直接重发，请先核对小红书实际发布情况");
        }
        Instant now = Instant.now();
        disp.setStatus(DispatchStatusEnum.PENDING.getCode());
        disp.setXhsJobId(null);
        disp.setNextAttemptAt(now);
        disp.setLastError(null);
        disp.setUpdatedAt(now);
        publishMapper.updateById(disp);
        return AiGenerationServiceImpl.toDispatchVO(disp);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AiResponsesVO.AutoPublishDispatchVO reconcileUncertainDispatch(Integer adminId,
                                                                          Long dispatchId,
                                                                          AiRequestsDTO.PublishReconcileDTO request) {
        AiPublishDispatchEntity disp = publishMapper.selectById(dispatchId);
        if (disp == null) {
            throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "自动发布记录不存在");
        }
        ReconciliationDecisionEnum decision = ReconciliationDecisionEnum.fromCode(request.getDecision());
        Instant now = Instant.now();

        disp.setReconciliationResult(decision.getCode());
        disp.setReconciliationNote(request.getNote());
        disp.setReconciledAt(now);
        disp.setReconciledByAdminId(adminId);
        if (decision == ReconciliationDecisionEnum.PUBLISHED) {
            disp.setStatus(DispatchStatusEnum.PUBLISHED.getCode());
            disp.setPublishedUrl(request.getPublishedUrl());
            disp.setCompletedAt(now);
        } else if (decision == ReconciliationDecisionEnum.NOT_PUBLISHED) {
            disp.setStatus(DispatchStatusEnum.FAILED.getCode());
            disp.setLastError("人工对账确认为未发布，允许重新投递");
            disp.setCompletedAt(now);
        } else {
            disp.setStatus(DispatchStatusEnum.UNCERTAIN.getCode());
        }
        disp.setUpdatedAt(now);
        publishMapper.updateById(disp);

        if (disp.getArticlePublishAttemptId() != null) {
            ArticlePublishAttemptEntity attempt = publishMapper.selectAttemptById(disp.getArticlePublishAttemptId());
            if (attempt != null) {
                attempt.setReconciliationResult(decision.getCode());
                attempt.setReconciliationNote(request.getNote());
                attempt.setPublishedUrl(request.getPublishedUrl());
                attempt.setReconciledAt(now);
                attempt.setReconciledByAdminId(adminId);
                if (decision == ReconciliationDecisionEnum.PUBLISHED) {
                    attempt.setStatus(ArticlePublishStatusEnum.PUBLISHED.getCode());
                } else if (decision == ReconciliationDecisionEnum.NOT_PUBLISHED) {
                    attempt.setStatus(ArticlePublishStatusEnum.FAILED.getCode());
                }
                attempt.setUpdatedAt(now);
                publishMapper.updatePublishAttempt(attempt);
            }
        }
        return AiGenerationServiceImpl.toDispatchVO(disp);
    }

    @Override
    public Map<String, Object> getXhsStatus(Integer adminId) {
        XhsMainEntities.CredentialEntity cred = xhsFacadeMapper.selectById(adminId);
        boolean saved = cred != null;
        boolean connected = false;
        boolean installed = false;
        String workerStatus = "offline";
        String message = "小红书独立执行器未连接";
        try {
            XhsWorkerStatusVO status = xhsWorkerFeignClient.getWorkerStatus();
            if (status != null) {
                connected = status.isConnected();
                installed = status.isInstalled();
                workerStatus = status.getWorkerStatus() != null ? status.getWorkerStatus() : CommonConstants.WORKER_STATUS_ONLINE;
                message = status.getMessage();
            }
        } catch (Exception ex) {
            message = "小红书执行器暂不可达: " + ex.getMessage();
        }
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("saved", saved);
        res.put("connected", connected);
        res.put("installed", installed);
        res.put("worker_status", workerStatus);
        res.put("message", message);
        return res;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> saveXhsLogin(Integer adminId, AiRequestsDTO.XhsLoginDTO request) {
        Instant now = Instant.now();
        XhsMainEntities.CredentialEntity entity = new XhsMainEntities.CredentialEntity();
        entity.setAdminId(adminId);
        entity.setEncryptedA1(cipherComponent.encrypt(request.getA1().trim()));
        entity.setEncryptedWebSession(cipherComponent.encrypt(request.getWebSession().trim()));
        entity.setVersion(1);
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        xhsFacadeMapper.upsertXhsCredential(entity);

        try {
            xhsWorkerFeignClient.submitJob(XhsJobSubmitRequestDTO.builder()
                    .jobId(UUID.randomUUID().toString().replace("-", ""))
                    .adminId(adminId)
                    .operation(BrowserJobOperationEnum.LOGIN.getCode())
                    .syncWait(true)
                    .build());
        } catch (Exception ex) {
            log.warn("通知小红书执行器刷新 Cookie 会话出现提示: {}", ex.getMessage());
        }
        return Map.of("message", "小红书登录 Cookie 已加密保存");
    }

    @Override
    public Map<String, Object> uploadXhsImages(Integer adminId, List<MultipartFile> files) {
        return saveUploadedImagesToSubDir(adminId, files, AiConstants.XHS_UPLOAD_SUB_DIR);
    }

    @Override
    public Map<String, Object> publishDirectXhsNote(Integer adminId, AiRequestsDTO.XhsDirectPostDTO request) {
        ensureXhsCredentialExists(adminId);
        if (request.getImages() == null || request.getImages().isEmpty()) {
            throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "请至少上传 1 张图片后再发布小红书笔记");
        }
        Path xhsDir = Paths.get(securityProperties.getStorageRootDir(), AiConstants.XHS_UPLOAD_SUB_DIR)
                .toAbsolutePath().normalize();
        List<XhsJobSubmitRequestDTO.EncodedImageFileDTO> encoded = new ArrayList<>();
        for (String rel : request.getImages()) {
            Path p = xhsDir.resolve(rel).normalize();
            if (!p.startsWith(xhsDir) || !Files.exists(p)) {
                throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "上传的图片不存在: " + rel);
            }
            encoded.add(encodeFile(p));
        }

        XhsJobStatusVO res = xhsWorkerFeignClient.submitJob(XhsJobSubmitRequestDTO.builder()
                .jobId(UUID.randomUUID().toString().replace("-", ""))
                .adminId(adminId)
                .operation(BrowserJobOperationEnum.POST.getCode())
                .syncWait(true)
                .title(trimToMax(request.getTitle(), XhsConstants.NOTE_TITLE_MAX_LENGTH))
                .content(trimToMax(request.getContent(), XhsConstants.NOTE_CONTENT_MAX_LENGTH))
                .images(encoded)
                .build());
        if (res != null && BrowserJobStateEnum.SUCCEEDED.getCode().equals(res.getState())) {
            return Map.of(
                    "message", "小红书图文发布成功",
                    "published_url", res.getPublishedUrl() != null ? res.getPublishedUrl() : ""
            );
        }
        String err = res != null && res.getError() != null ? res.getError() : "小红书发布未成功";
        throw new BusinessException(ErrorCodeEnum.UPSTREAM_ERROR, err);
    }

    @Override
    public XhsVerificationVO getXhsVerification(Integer adminId, String version) {
        try {
            return xhsWorkerFeignClient.getVerificationQr(adminId, version);
        } catch (Exception ex) {
            return XhsVerificationVO.builder().required(false).build();
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void handleXhsCompletionCallback(String jobId) {
        if (jobId == null || jobId.isBlank()) {
            return;
        }
        XhsMainEntities.BrowserJobReadEntity jobRow = xhsFacadeMapper.selectBrowserJobResult(
                XhsConstants.NAMESPACE_XHS, jobId.trim()
        );
        if (jobRow == null) {
            return;
        }
        Instant now = Instant.now();
        xhsFacadeMapper.markCallbackDelivered(XhsConstants.NAMESPACE_XHS, jobId.trim(), now);

        AiPublishDispatchEntity disp = publishMapper.selectDispatchByXhsJobId(jobId.trim());
        if (disp != null) {
            applyBrowserJobResultToDispatch(disp, jobRow, now);
        }
    }

    @Override
    public void processDueAutoPublishDispatches() {
        Instant now = Instant.now();
        List<AiPublishDispatchEntity> dueList = publishMapper.selectDueDispatches(now, 5);
        for (AiPublishDispatchEntity disp : dueList) {
            try {
                processSingleDispatch(disp, now);
            } catch (Exception ex) {
                log.error("处理自动发布分发异常: dispatchId={}", disp.getId(), ex);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private void processSingleDispatch(AiPublishDispatchEntity disp, Instant now) {
        AiDraftEntity draft = draftMapper.selectById(disp.getDraftId());
        if (draft == null) {
            disp.setStatus(DispatchStatusEnum.FAILED.getCode());
            disp.setLastError("关联草稿已被删除");
            disp.setUpdatedAt(now);
            publishMapper.updateById(disp);
            return;
        }

        if (PublishChannelEnum.QQ.getCode().equalsIgnoreCase(disp.getChannel())) {
            Map<String, Object> snap = jsonComponent.toMapOrEmpty(disp.getPayloadSnapshot());
            Integer botId = snap.get("qq_bot_id") instanceof Number n ? n.intValue() : null;
            List<String> groups = snap.get("qq_group_openids") instanceof List<?> list
                    ? list.stream().map(String::valueOf).toList()
                    : Collections.emptyList();
            // 同一分发始终使用相同的发布标识，复用投递表按发布标识和群建立的唯一约束。
            String attemptId = UUID.nameUUIDFromBytes((AiConstants.QQ_DISPATCH_PREFIX + disp.getId())
                    .getBytes(StandardCharsets.UTF_8)).toString();
            // 条件更新先锁定分发行。入队失败则一并回滚，提交之前消费者看不到投递记录。
            transactions.executeWithoutResult(tx -> {
                if (publishMapper.markQqEnqueued(disp.getId(), attemptId, now) == 0) return;
                qqChannelService.enqueueArticlePublishDeliveries(
                        draft.getId(), attemptId, botId, groups, draft.getTitle(), draft.getContent()
                );
            });
            return;
        }

        // 小红书自动发布：若已有 xhsJobId 则仅补查数据库权威结果，绝不重复提交发帖！
        if (disp.getXhsJobId() != null && !disp.getXhsJobId().isBlank()) {
            XhsMainEntities.BrowserJobReadEntity jobRow = xhsFacadeMapper.selectBrowserJobResult(
                    XhsConstants.NAMESPACE_XHS, disp.getXhsJobId()
            );
            if (jobRow != null && BrowserJobStateEnum.fromCode(jobRow.getState()).isTerminal()) {
                applyBrowserJobResultToDispatch(disp, jobRow, now);
            } else {
                disp.setStatus(DispatchStatusEnum.RECONCILING.getCode());
                disp.setNextAttemptAt(now.plusSeconds(10));
                disp.setUpdatedAt(now);
                publishMapper.updateById(disp);
            }
            return;
        }

        Integer adminId = disp.getOwnerAdminId() != null ? disp.getOwnerAdminId() : 1;
        List<XhsJobSubmitRequestDTO.EncodedImageFileDTO> images = collectArticleEncodedImages(draft);
        if (images.isEmpty()) {
            disp.setStatus(DispatchStatusEnum.FAILED.getCode());
            disp.setLastError("自动发布小红书缺少可用配图或原帖截图");
            disp.setCompletedAt(now);
            disp.setUpdatedAt(now);
            publishMapper.updateById(disp);
            return;
        }

        String xhsJobId = UUID.randomUUID().toString().replace("-", "");
        String attemptId = UUID.randomUUID().toString();
        ArticlePublishAttemptEntity attempt = new ArticlePublishAttemptEntity();
        attempt.setAttemptId(attemptId);
        attempt.setArticleId(draft.getId());
        attempt.setChannel(PublishChannelEnum.XHS.getCode());
        attempt.setStatus(ArticlePublishStatusEnum.QUEUED.getCode());
        attempt.setTargetSummary("AI 监听任务自动发布小红书");
        attempt.setDeliveryCount(1);
        attempt.setStartedAt(now);
        attempt.setCreatedAt(now);
        attempt.setUpdatedAt(now);
        publishMapper.insertPublishAttempt(attempt);

        // 先将固定 xhsJobId 持久化落库，再通过 OpenFeign 异步提交任务
        disp.setXhsJobId(xhsJobId);
        disp.setArticlePublishAttemptId(attemptId);
        disp.setStatus(DispatchStatusEnum.DISPATCHING.getCode());
        disp.setAttempts((disp.getAttempts() == null ? 0 : disp.getAttempts()) + 1);
        disp.setStartedAt(now);
        disp.setNextAttemptAt(now.plusSeconds(10));
        disp.setUpdatedAt(now);
        publishMapper.updateById(disp);

        try {
            xhsWorkerFeignClient.submitJob(XhsJobSubmitRequestDTO.builder()
                    .jobId(xhsJobId)
                    .adminId(adminId)
                    .operation(BrowserJobOperationEnum.POST.getCode())
                    .syncWait(false)
                    .title(trimToMax(draft.getTitle(), XhsConstants.NOTE_TITLE_MAX_LENGTH))
                    .content(trimToMax(draft.getContent(), XhsConstants.NOTE_CONTENT_MAX_LENGTH))
                    .images(images)
                    .build());
        } catch (Exception ex) {
            disp.setStatus(DispatchStatusEnum.RECONCILING.getCode());
            disp.setLastError("提交或等待执行器响应中断，正在自动补查任务结果: " + ex.getMessage());
            disp.setNextAttemptAt(now.plusSeconds(10));
            disp.setUpdatedAt(Instant.now());
            publishMapper.updateById(disp);
        }
    }

    private void applyBrowserJobResultToDispatch(AiPublishDispatchEntity disp,
                                                 XhsMainEntities.BrowserJobReadEntity jobRow,
                                                 Instant now) {
        if (disp.getReconciledAt() != null) {
            return;
        }
        Map<String, Object> dataMap = jsonComponent.toMapOrEmpty(jobRow.getData());
        BrowserJobStateEnum state = BrowserJobStateEnum.fromCode(jobRow.getState());
        String publishedUrl = dataMap.get("published_url") != null ? String.valueOf(dataMap.get("published_url")) : null;

        if (state == BrowserJobStateEnum.SUCCEEDED) {
            disp.setStatus(DispatchStatusEnum.PUBLISHED.getCode());
            disp.setPublishedUrl(publishedUrl);
            disp.setLastError(null);
            disp.setCompletedAt(now);
        } else if (state == BrowserJobStateEnum.FAILED && Boolean.TRUE.equals(dataMap.get("failure_confirmed"))) {
            disp.setStatus(DispatchStatusEnum.FAILED.getCode());
            disp.setLastError(jobRow.getError() != null ? jobRow.getError() : "小红书执行器确认未发布");
            disp.setCompletedAt(now);
        } else {
            disp.setStatus(DispatchStatusEnum.UNCERTAIN.getCode());
            disp.setLastError(jobRow.getError() != null ? jobRow.getError() : "发布点击后结果不确定，请人工核对");
            disp.setCompletedAt(now);
        }
        disp.setUpdatedAt(now);
        publishMapper.updateById(disp);

        if (disp.getArticlePublishAttemptId() != null) {
            ArticlePublishAttemptEntity attempt = publishMapper.selectAttemptById(disp.getArticlePublishAttemptId());
            if (attempt != null) {
                attempt.setStatus(DispatchStatusEnum.PUBLISHED.getCode().equals(disp.getStatus())
                        ? ArticlePublishStatusEnum.PUBLISHED.getCode()
                        : (DispatchStatusEnum.FAILED.getCode().equals(disp.getStatus())
                        ? ArticlePublishStatusEnum.FAILED.getCode()
                        : ArticlePublishStatusEnum.UNCERTAIN.getCode()));
                attempt.setPublishedUrl(publishedUrl);
                attempt.setError(disp.getLastError());
                attempt.setCompletedAt(now);
                attempt.setUpdatedAt(now);
                publishMapper.updatePublishAttempt(attempt);
            }
        }
    }

    private List<XhsJobSubmitRequestDTO.EncodedImageFileDTO> collectArticleEncodedImages(AiDraftEntity article) {
        List<XhsJobSubmitRequestDTO.EncodedImageFileDTO> list = new ArrayList<>();
        Map<String, Object> meta = jsonComponent.toMapOrEmpty(article.getMetadata());
        boolean includeShot = !Boolean.FALSE.equals(meta.get(AiConstants.INCLUDE_SOURCE_SCREENSHOT));

        if (includeShot && article.getSourceTweetId() != null) {
            TweetEntity tw = tweetService.getEntityByDbId(article.getSourceTweetId());
            if (tw != null) {
                try {
                    Path shotPath = tweetService.getScreenshotFilePath(tw.getTweetId());
                    list.add(encodeFile(shotPath));
                } catch (Exception ignored) {
                }
            }
        }
        for (String rel : jsonComponent.toStringListOrEmpty(article.getImages())) {
            try {
                Path imgPath = resolveArticleImagePath(rel);
                list.add(encodeFile(imgPath));
            } catch (Exception ignored) {
            }
        }
        return list;
    }

    private XhsJobSubmitRequestDTO.EncodedImageFileDTO encodeFile(Path filePath) {
        try {
            byte[] bytes = Files.readAllBytes(filePath);
            String name = filePath.getFileName().toString();
            String ct = name.toLowerCase().endsWith(".png") ? "image/png" : "image/jpeg";
            return XhsJobSubmitRequestDTO.EncodedImageFileDTO.builder()
                    .fileName(name)
                    .contentType(ct)
                    .base64Content(Base64.getEncoder().encodeToString(bytes))
                    .build();
        } catch (Exception ex) {
            throw new BusinessException(ErrorCodeEnum.INTERNAL_ERROR, "读取待发布图片文件失败");
        }
    }

    private Map<String, Object> saveUploadedImagesToSubDir(Integer adminId, List<MultipartFile> files, String subDir) {
        if (files == null || files.isEmpty()) {
            throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "请选择要上传的图片文件");
        }
        Path baseDir = Paths.get(securityProperties.getStorageRootDir(), subDir).toAbsolutePath().normalize();
        List<Map<String, String>> saved = new ArrayList<>();
        try {
            for (MultipartFile file : files) {
                if (file.isEmpty()) {
                    continue;
                }
                String orig = file.getOriginalFilename() != null ? file.getOriginalFilename() : "image.png";
                String ext = orig.contains(".") ? orig.substring(orig.lastIndexOf('.')).toLowerCase() : ".png";
                if (!List.of(".png", ".jpg", ".jpeg", ".webp").contains(ext)) {
                    ext = ".png";
                }
                String rel = adminId + "/" + UUID.randomUUID().toString().replace("-", "") + ext;
                Path target = baseDir.resolve(rel).normalize();
                Files.createDirectories(target.getParent());
                Files.write(target, file.getBytes());
                saved.add(Map.of("path", rel));
            }
        } catch (Exception ex) {
            throw new BusinessException(ErrorCodeEnum.INTERNAL_ERROR, "保存上传图片失败: " + ex.getMessage());
        }
        return Map.of("files", saved);
    }

    private List<AiResponsesVO.ArticleVO> enrichArticleVOs(List<AiDraftEntity> drafts) {
        if (drafts == null || drafts.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> draftIds = drafts.stream().map(AiDraftEntity::getId).toList();
        List<Long> tweetDbIds = drafts.stream()
                .map(AiDraftEntity::getSourceTweetId)
                .filter(id -> id != null)
                .distinct()
                .toList();

        Map<Long, TweetEntity> tweetMap = new HashMap<>();
        for (TweetEntity t : tweetService.listEntitiesByDbIds(tweetDbIds)) {
            tweetMap.put(t.getId(), t);
        }
        Map<Integer, MonitoredUserEntity> userMap = monitoredUserService.mapByIds(
                tweetMap.values().stream().map(TweetEntity::getMonitoredUserId).distinct().toList()
        );

        Map<Long, List<AiResponsesVO.AutoPublishDispatchVO>> dispatchesByDraft = new HashMap<>();
        for (AiPublishDispatchEntity disp : publishMapper.selectDispatchesByDraftIds(draftIds)) {
            dispatchesByDraft.computeIfAbsent(disp.getDraftId(), k -> new ArrayList<>())
                    .add(AiGenerationServiceImpl.toDispatchVO(disp));
        }

        return drafts.stream().map(d -> {
            TweetEntity tw = d.getSourceTweetId() != null ? tweetMap.get(d.getSourceTweetId()) : null;
            MonitoredUserEntity u = tw != null ? userMap.get(tw.getMonitoredUserId()) : null;
            String sourceUrl = tw != null && u != null
                    ? "https://x.com/" + u.getUsername() + "/status/" + tw.getTweetId()
                    : null;
            AiResponsesVO.SourceScreenshotBriefVO shotBrief = null;
            if (tw != null) {
                TweetScreenshotEntity shot = tweetService.getScreenshotRecord(tw.getTweetId());
                if (shot != null && ScreenshotStatusEnum.SUCCEEDED.getCode().equals(shot.getStatus())) {
                    shotBrief = new AiResponsesVO.SourceScreenshotBriefVO(
                            tw.getTweetId(), shot.getCapturedAt(), shot.getSha256()
                    );
                }
            }
            Map<String, Object> meta = jsonComponent.toMapOrEmpty(d.getMetadata());
            Boolean includeShot = !Boolean.FALSE.equals(meta.get(AiConstants.INCLUDE_SOURCE_SCREENSHOT));

            return AiResponsesVO.ArticleVO.builder()
                    .id(d.getId())
                    .jobId(d.getJobId())
                    .sourceTweetId(tw != null ? tw.getTweetId() : null)
                    .sourceUrl(sourceUrl)
                    .sourceScreenshot(shotBrief)
                    .includeSourceScreenshot(includeShot)
                    .articleSource(d.getArticleSource())
                    .title(d.getTitle())
                    .content(d.getContent())
                    .excerpt(d.getExcerpt())
                    .images(jsonComponent.toStringListOrEmpty(d.getImages()))
                    .publishStatus(d.getPublishStatus())
                    .autoPublishDispatches(dispatchesByDraft.getOrDefault(d.getId(), Collections.emptyList()))
                    .publishChannel(d.getPublishChannel())
                    .publishError(d.getPublishError())
                    .publishedAt(d.getPublishedAt())
                    .revision(d.getRevision())
                    .createdAt(d.getCreatedAt())
                    .updatedAt(d.getUpdatedAt())
                    .build();
        }).toList();
    }

    private void ensureXhsCredentialExists(Integer adminId) {
        if (xhsFacadeMapper.selectById(adminId) == null) {
            throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "尚未保存小红书登录态，请先前往「数据源 → 小红书」录入 Cookie");
        }
    }

    private AiDraftEntity getRequiredArticle(Long id) {
        AiDraftEntity entity = draftMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "文章不存在: id=" + id);
        }
        return entity;
    }

    private String trimToMax(String text, int maxLen) {
        if (text == null) {
            return "";
        }
        String t = text.trim();
        return t.length() <= maxLen ? t : t.substring(0, maxLen);
    }
}
