package com.autox.xhsworker.service.impl;

import com.autox.api.dto.XhsJobSubmitRequestDTO;
import com.autox.api.vo.XhsJobStatusVO;
import com.autox.api.vo.XhsVerificationVO;
import com.autox.api.vo.XhsWorkerStatusVO;
import com.autox.common.components.CredentialCipherComponent;
import com.autox.common.components.JsonComponent;
import com.autox.common.constant.CommonConstants;
import com.autox.common.constant.NacosConstants;
import com.autox.common.constant.XhsConstants;
import com.autox.common.enums.BrowserJobOperationEnum;
import com.autox.common.enums.BrowserJobStateEnum;
import com.autox.common.enums.ErrorCodeEnum;
import com.autox.common.exception.BusinessException;
import com.autox.common.vo.MessageVO;
import com.autox.xhsworker.components.BrowserAutomationExecutor;
import com.autox.xhsworker.config.XhsWorkerProperties;
import com.autox.xhsworker.constant.XhsWorkerConstants;
import com.autox.xhsworker.dto.XTweetCaptureResultDTO;
import com.autox.xhsworker.dto.XhsPublishExecutionResultDTO;
import com.autox.xhsworker.entity.BrowserJobResultEntity;
import com.autox.xhsworker.entity.XiaohongshuCredentialEntity;
import com.autox.xhsworker.enums.XhsFailureStageEnum;
import com.autox.xhsworker.exception.XhsJobExecutionException;
import com.autox.xhsworker.mapper.BrowserJobResultMapper;
import com.autox.xhsworker.mapper.XiaohongshuCredentialMapper;
import com.autox.xhsworker.service.XhsJobExecutionService;
import com.autox.xhsworker.vo.WorkerHealthVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.InetAddress;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * 小红书与浏览器任务执行编排业务服务实现类
 * <p>
 * 核心执行与持久化逻辑说明：
 * 1. 请求指纹幂等保护：对每个入站任务的 {@code operation}、{@code adminId}、标题/正文摘要或推文参数及上传图片字节计算
 *    不可变 SHA-256 指纹并写入 {@code browser_job_results}（命名空间 {@code xhs}）。相同 {@code jobId} + 相同指纹重复提交时
 *    直接返回既有状态或复用本地正在运行的 {@link CompletableFuture}，绝不重复触发发帖；若相同 {@code jobId} 携带不同载荷，
 *    立即拒绝并返回 HTTP 409 冲突。
 * 2. 同步与异步双模支持：
 *    - {@code syncWait = true}（管理员手动发布、Cookie 登录态保存、轮询器同步原帖截图）：在线程池受理后同步等待结果返回；
 *      若 {@code post} 任务在同步等待窗口超时而底层浏览器线程尚未退出，仅向当前 HTTP 调用方返回 {@code uncertain} 提示，
 *      不覆盖数据库运行记录，待底层浏览器线程真正结束后再将权威结果落盘并触发完成回调。
 *    - {@code syncWait = false}（AI 监听自动分发发布）：持久化 {@code running} 记录后立即返回，后台执行结束后写入终态并
 *      设置 {@code next_callback_at = NOW()}，交由 {@link com.autox.xhsworker.components.XhsCompletionCallbackScheduler}
 *      可靠回调主后端。
 * 3. 活跃租约自动续期与临时产物清理：定时为本节点内存中的活跃任务续期 {@code lease_expires_at}，并清理超过保留期的临时截图文件。
 */
@Slf4j
@Service
public class XhsJobExecutionServiceImpl implements XhsJobExecutionService {

    private static final Pattern JOB_ID_PATTERN = Pattern.compile(XhsWorkerConstants.VALID_JOB_ID_REGEX);

    private static final List<String> KNOWN_DEFINITE_STATES = List.of(
            BrowserJobStateEnum.SUCCEEDED.getCode(),
            BrowserJobStateEnum.FAILED.getCode()
    );

    private final XhsWorkerProperties workerProperties;
    private final XiaohongshuCredentialMapper credentialMapper;
    private final BrowserJobResultMapper jobResultMapper;
    private final BrowserAutomationExecutor browserAutomationExecutor;
    private final CredentialCipherComponent cipherComponent;
    private final JsonComponent jsonComponent;
    private final ThreadPoolTaskExecutor jobTaskExecutor;
    private final String workerId;

    /**
     * 当前节点正在执行中的任务 Future 注册表（用于同节点重入等待与定时租约续期）
     */
    private final Map<String, CompletableFuture<XhsJobStatusVO>> inflightJobs = new ConcurrentHashMap<>();

    /**
     * 当前节点活跃执行任务计数器
     */
    private final AtomicInteger activeJobCount = new AtomicInteger(0);

    public XhsJobExecutionServiceImpl(
            XhsWorkerProperties workerProperties,
            XiaohongshuCredentialMapper credentialMapper,
            BrowserJobResultMapper jobResultMapper,
            BrowserAutomationExecutor browserAutomationExecutor,
            CredentialCipherComponent cipherComponent,
            JsonComponent jsonComponent,
            @Qualifier(XhsWorkerConstants.JOB_EXECUTOR_BEAN_NAME) ThreadPoolTaskExecutor jobTaskExecutor) {
        this.workerProperties = workerProperties;
        this.credentialMapper = credentialMapper;
        this.jobResultMapper = jobResultMapper;
        this.browserAutomationExecutor = browserAutomationExecutor;
        this.cipherComponent = cipherComponent;
        this.jsonComponent = jsonComponent;
        this.jobTaskExecutor = jobTaskExecutor;
        this.workerId = buildWorkerInstanceId();
    }

    @Override
    public XhsWorkerStatusVO getWorkerStatus() {
        boolean runtimeInstalled = browserAutomationExecutor.verifyRuntimeInstalled();
        String statusLabel = runtimeInstalled
                ? CommonConstants.WORKER_STATUS_ONLINE
                : XhsWorkerConstants.WORKER_STATUS_DEGRADED;
        String message = runtimeInstalled
                ? "小红书独立浏览器执行器运行就绪"
                : "Playwright 浏览器内核未安装就绪，请检查容器浏览器运行时";
        return XhsWorkerStatusVO.builder()
                .installed(runtimeInstalled)
                .connected(true)
                .browserPoolSize(workerProperties.normalizedBrowserPoolSize())
                .activeJobs(activeJobCount.get())
                .workerStatus(statusLabel)
                .message(message)
                .build();
    }

    @Override
    public WorkerHealthVO getLiveHealth() {
        return WorkerHealthVO.builder()
                .status(XhsWorkerConstants.HEALTH_STATUS_OK)
                .service(NacosConstants.XHS_WORKER_SERVICE_NAME)
                .activeJobs(activeJobCount.get())
                .timestamp(Instant.now())
                .build();
    }

    @Override
    public WorkerHealthVO getReadyHealth() {
        boolean dbReady = checkDatabaseConnectivity();
        boolean browserReady = browserAutomationExecutor.verifyRuntimeInstalled();
        String overallStatus = dbReady
                ? XhsWorkerConstants.HEALTH_STATUS_OK
                : XhsWorkerConstants.HEALTH_STATUS_NOT_READY;
        return WorkerHealthVO.builder()
                .status(overallStatus)
                .service(NacosConstants.XHS_WORKER_SERVICE_NAME)
                .databaseReady(dbReady)
                .browserRuntimeReady(browserReady)
                .activeJobs(activeJobCount.get())
                .timestamp(Instant.now())
                .build();
    }

    @Override
    public XhsJobStatusVO submitJob(XhsJobSubmitRequestDTO request) {
        if (request == null) {
            throw new BusinessException(ErrorCodeEnum.BAD_REQUEST, "浏览器任务提交请求体不能为空");
        }
        String jobId = normalizeAndValidateJobId(request.getJobId());
        BrowserJobOperationEnum operation = parseOperation(request.getOperation());
        Integer effectiveAdminId = resolveEffectiveAdminId(operation, request.getAdminId());
        validateOperationParameters(operation, request);

        String fingerprint = computeRequestFingerprint(operation, effectiveAdminId, request);

        // 步骤 1：幂等检查是否已存在相同 job_id 的持久化记录
        BrowserJobResultEntity existing = jobResultMapper.selectByNamespaceAndJobId(
                XhsConstants.NAMESPACE_XHS, jobId
        );
        if (existing != null) {
            verifyIdempotentRequestMatch(existing, effectiveAdminId, fingerprint);
            return resolveExistingJobResponse(existing, operation, request.isSyncWait());
        }

        // 步骤 2：在异步任务池排队达到饱和阈值时快速拒绝（未落库前拒绝允许调用方安全稍后重试）
        if (inflightJobs.size() >= workerProperties.normalizedMaxConcurrency() * 4) {
            throw new BusinessException(ErrorCodeEnum.RATE_LIMITED, "浏览器执行器任务队列已满，请稍后重试");
        }

        // 步骤 3：原子写入 running 受理记录，使用联合主键冲突检测解决多请求并发竞争
        Instant now = Instant.now();
        long leaseSeconds = workerProperties.normalizedJobTimeoutSeconds()
                + XhsWorkerConstants.JOB_LEASE_GRACE_SECONDS;
        Map<String, Object> initialData = new LinkedHashMap<>();
        initialData.put(XhsWorkerConstants.DATA_KEY_OPERATION, operation.getCode());
        initialData.put(XhsWorkerConstants.DATA_KEY_MESSAGE, "任务已受理，等待浏览器执行");

        BrowserJobResultEntity acceptedEntity = new BrowserJobResultEntity();
        acceptedEntity.setNamespace(XhsConstants.NAMESPACE_XHS);
        acceptedEntity.setJobId(jobId);
        acceptedEntity.setAdminId(effectiveAdminId);
        acceptedEntity.setFingerprint(fingerprint);
        acceptedEntity.setState(BrowserJobStateEnum.RUNNING.getCode());
        acceptedEntity.setData(jsonComponent.toJson(initialData));
        acceptedEntity.setWorkerId(workerId);
        acceptedEntity.setLeaseExpiresAt(now.plusSeconds(leaseSeconds));
        acceptedEntity.setCallbackAttempts(0);
        acceptedEntity.setStartedAt(now);
        acceptedEntity.setCreatedAt(now);
        acceptedEntity.setUpdatedAt(now);

        int inserted = jobResultMapper.insertRunningIfAbsent(acceptedEntity);
        if (inserted == 0) {
            BrowserJobResultEntity raced = jobResultMapper.selectByNamespaceAndJobId(
                    XhsConstants.NAMESPACE_XHS, jobId
            );
            if (raced == null) {
                throw new BusinessException(ErrorCodeEnum.CONFLICT, "任务受理状态并发冲突，请重试");
            }
            verifyIdempotentRequestMatch(raced, effectiveAdminId, fingerprint);
            return resolveExistingJobResponse(raced, operation, request.isSyncWait());
        }

        // 步骤 4：注册内存 Future 并提交后台线程池执行；若线程池拒绝则立即将持久化记录收敛为明确未执行失败
        CompletableFuture<XhsJobStatusVO> executionFuture = new CompletableFuture<>();
        inflightJobs.put(jobId, executionFuture);
        try {
            jobTaskExecutor.execute(() -> runAcceptedJobInBackground(
                    jobId, effectiveAdminId, operation, request, executionFuture
            ));
        } catch (Exception rejectEx) {
            inflightJobs.remove(jobId);
            XhsJobStatusVO failedStatus = persistTerminalOutcome(
                    jobId,
                    operation,
                    BrowserJobStateEnum.FAILED,
                    Boolean.TRUE,
                    "浏览器任务线程池繁忙，任务尚未启动执行",
                    null,
                    null,
                    null,
                    null
            );
            executionFuture.complete(failedStatus);
            throw new BusinessException(ErrorCodeEnum.RATE_LIMITED, "浏览器执行器繁忙，任务未启动，请稍后重试");
        }

        // 步骤 5：根据 syncWait 决定立即返回 running 受理态或同步等待任务完成
        if (!request.isSyncWait()) {
            return toJobStatusVO(acceptedEntity);
        }
        return awaitInflightFuture(jobId, operation, executionFuture);
    }

    @Override
    public XhsJobStatusVO getJobStatus(String jobId) {
        String normalizedId = normalizeAndValidateJobId(jobId);
        BrowserJobResultEntity entity = jobResultMapper.selectByNamespaceAndJobId(
                XhsConstants.NAMESPACE_XHS, normalizedId
        );
        if (entity == null) {
            throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "未找到指定的浏览器任务记录: " + normalizedId);
        }
        return toJobStatusVO(entity);
    }

    @Override
    public byte[] loadCapturedScreenshotBytes(String jobId) {
        String normalizedId = normalizeAndValidateJobId(jobId);
        BrowserJobResultEntity entity = jobResultMapper.selectByNamespaceAndJobId(
                XhsConstants.NAMESPACE_XHS, normalizedId
        );
        if (entity == null || !BrowserJobStateEnum.SUCCEEDED.getCode().equals(entity.getState())) {
            throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "原帖截图任务尚未完成或不存在");
        }
        Path screenshotFile = resolveScreenshotFilePath(normalizedId);
        if (!Files.isRegularFile(screenshotFile)) {
            throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "原帖截图临时 PNG 文件不存在或已过期清理");
        }
        try {
            return Files.readAllBytes(screenshotFile);
        } catch (IOException ex) {
            log.error("读取原帖截图 PNG 文件失败: jobId={}", normalizedId, ex);
            throw new BusinessException(ErrorCodeEnum.INTERNAL_ERROR, "读取原帖截图二进制文件失败");
        }
    }

    @Override
    public XhsVerificationVO getVerificationQr(Integer adminId, String version) {
        if (adminId == null || adminId <= 0) {
            throw new BusinessException(ErrorCodeEnum.BAD_REQUEST, "管理员 ID 不合法");
        }
        return browserAutomationExecutor.getVerificationQr(adminId, version);
    }

    @Override
    public MessageVO recycleBrowser(Integer adminId) {
        if (adminId == null || adminId <= 0) {
            throw new BusinessException(ErrorCodeEnum.BAD_REQUEST, "管理员 ID 不合法");
        }
        boolean recycled = browserAutomationExecutor.recycleAdminContext(adminId);
        String msg = recycled
                ? "已回收管理员持久化浏览器实例（磁盘登录资料已保留）"
                : "当前管理员无驻留的活跃浏览器实例，无需回收";
        return MessageVO.of(msg);
    }

    /**
     * 定时为当前节点内存中的运行中任务续期 PostgreSQL 租约，并顺带清理过期的临时原帖截图文件
     */
    @Scheduled(
            fixedDelay = XhsWorkerConstants.LEASE_RENEW_INTERVAL_MS,
            initialDelay = XhsWorkerConstants.LEASE_RENEW_INTERVAL_MS
    )
    public void maintainActiveLeasesAndTempArtifacts() {
        renewInflightJobLeases();
        cleanupExpiredScreenshotFiles();
    }

    // ==================== 后台任务分发执行与持久化状态转换方法 ====================

    /**
     * 在后台线程池中执行已落库受理的浏览器任务，并保证无论何种异常均持久化真实终态
     */
    private void runAcceptedJobInBackground(String jobId,
                                            Integer adminId,
                                            BrowserJobOperationEnum operation,
                                            XhsJobSubmitRequestDTO request,
                                            CompletableFuture<XhsJobStatusVO> future) {
        activeJobCount.incrementAndGet();
        XhsJobStatusVO finalStatus = null;
        try {
            finalStatus = switch (operation) {
                case LOGIN -> executeLoginOperation(jobId, adminId);
                case POST -> executePostOperation(jobId, adminId, request);
                case X_SCREENSHOT -> executeXScreenshotOperation(jobId, request);
            };
        } catch (XhsJobExecutionException jobEx) {
            finalStatus = handleStageExecutionException(jobId, operation, jobEx);
        } catch (BusinessException bizEx) {
            finalStatus = persistTerminalOutcome(
                    jobId,
                    operation,
                    BrowserJobStateEnum.FAILED,
                    Boolean.TRUE,
                    bizEx.getMessage(),
                    null,
                    null,
                    null,
                    null
            );
        } catch (Throwable unexpected) {
            log.error("执行浏览器任务出现未预期异常: jobId={}, operation={}", jobId, operation.getCode(), unexpected);
            BrowserJobStateEnum fallbackState = operation == BrowserJobOperationEnum.POST
                    ? BrowserJobStateEnum.UNCERTAIN
                    : BrowserJobStateEnum.FAILED;
            Boolean confirmed = operation != BrowserJobOperationEnum.POST;
            finalStatus = persistTerminalOutcome(
                    jobId,
                    operation,
                    fallbackState,
                    confirmed,
                    "浏览器任务执行异常中断: " + safeTruncateError(unexpected.getMessage()),
                    null,
                    null,
                    null,
                    null
            );
        } finally {
            activeJobCount.decrementAndGet();
            inflightJobs.remove(jobId);
            if (finalStatus != null) {
                future.complete(finalStatus);
            } else {
                future.completeExceptionally(new IllegalStateException("任务结束但未能生成状态视图"));
            }
        }
    }

    /**
     * 执行 LOGIN 操作：从 PostgreSQL 读取并解密管理员小红书 Cookie，写入持久化浏览器配置目录
     */
    private XhsJobStatusVO executeLoginOperation(String jobId, Integer adminId) {
        DecryptedXhsCookies cookies = loadAndDecryptAdminCookies(adminId);
        browserAutomationExecutor.saveLoginCookies(
                adminId, cookies.a1(), cookies.webSession(), cookies.version()
        );
        return persistTerminalOutcome(
                jobId,
                BrowserJobOperationEnum.LOGIN,
                BrowserJobStateEnum.SUCCEEDED,
                null,
                null,
                "小红书持久化浏览器登录态已保存",
                null,
                null,
                null
        );
    }

    /**
     * 执行 POST 操作：解码跨节点传输的 Base64 图片至专属临时目录 -> 读取解密管理员 Cookie ->
     * 执行 Playwright 创作者中心图文发布 -> 持久化终态并初始化完成回调 -> 销毁临时上传图片目录
     */
    private XhsJobStatusVO executePostOperation(String jobId,
                                                Integer adminId,
                                                XhsJobSubmitRequestDTO request) {
        Path jobUploadDir = null;
        try {
            DecryptedXhsCookies cookies = loadAndDecryptAdminCookies(adminId);
            jobUploadDir = prepareUploadDirectory(jobId);
            List<Path> decodedImageFiles = decodeRequestImagesToFiles(jobUploadDir, request.getImages());

            XhsPublishExecutionResultDTO publishResult = browserAutomationExecutor.publishImageNote(
                    adminId,
                    cookies.a1(),
                    cookies.webSession(),
                    cookies.version(),
                    request.getTitle().trim(),
                    request.getContent() != null ? request.getContent() : "",
                    decodedImageFiles
            );
            if (!publishResult.isSuccess()) {
                return persistTerminalOutcome(
                        jobId,
                        BrowserJobOperationEnum.POST,
                        BrowserJobStateEnum.UNCERTAIN,
                        Boolean.FALSE,
                        "小红书页面未返回明确的发布确认状态，请核对创作者中心结果",
                        null,
                        null,
                        null,
                        null
                );
            }
            return persistTerminalOutcome(
                    jobId,
                    BrowserJobOperationEnum.POST,
                    BrowserJobStateEnum.SUCCEEDED,
                    null,
                    null,
                    publishResult.getMessage(),
                    publishResult.getPublishedUrl(),
                    publishResult.getNoteId(),
                    null
            );
        } finally {
            deleteDirectoryQuietly(jobUploadDir);
        }
    }

    /**
     * 执行 X_SCREENSHOT 操作：在隔离临时标签页校验截取 X 公开原帖 `<article>` PNG，落盘临时文件以供下载接口拉取
     */
    private XhsJobStatusVO executeXScreenshotOperation(String jobId, XhsJobSubmitRequestDTO request) {
        int expectedMediaCount = request.getExpectedMediaCount() != null
                ? request.getExpectedMediaCount()
                : 0;
        XTweetCaptureResultDTO captureResult = browserAutomationExecutor.capturePublicXTweet(
                request.getTweetId().trim(),
                request.getUsername().trim(),
                request.getExpectedText(),
                expectedMediaCount
        );

        Path targetPngFile = resolveScreenshotFilePath(jobId);
        try {
            Files.createDirectories(targetPngFile.getParent());
            Files.write(targetPngFile, captureResult.getPngBytes());
        } catch (IOException ex) {
            throw new XhsJobExecutionException(
                    XhsFailureStageEnum.PRE_SUBMIT,
                    "写入 X 原帖截图临时 PNG 文件失败",
                    ex
            );
        }

        XhsJobStatusVO.ScreenshotResultMeta meta = XhsJobStatusVO.ScreenshotResultMeta.builder()
                .screenshotReady(true)
                .sizeBytes(captureResult.getPngBytes().length)
                .sha256(captureResult.getSha256())
                .width(captureResult.getWidth())
                .height(captureResult.getHeight())
                .canonicalUrl(captureResult.getCanonicalUrl())
                .authorUsername(captureResult.getAuthorUsername())
                .capturedAt(captureResult.getCapturedAt())
                .build();

        return persistTerminalOutcome(
                jobId,
                BrowserJobOperationEnum.X_SCREENSHOT,
                BrowserJobStateEnum.SUCCEEDED,
                null,
                null,
                "X 原帖截图采集完成",
                null,
                null,
                meta
        );
    }

    /**
     * 将携带阶段标记的自动化异常映射为精确的 {@code failed (failureConfirmed=true)} 或 {@code uncertain} 状态
     */
    private XhsJobStatusVO handleStageExecutionException(String jobId,
                                                         BrowserJobOperationEnum operation,
                                                         XhsJobExecutionException jobEx) {
        if (operation != BrowserJobOperationEnum.POST) {
            return persistTerminalOutcome(
                    jobId,
                    operation,
                    BrowserJobStateEnum.FAILED,
                    Boolean.TRUE,
                    safeTruncateError(jobEx.getMessage()),
                    null,
                    null,
                    null,
                    null
            );
        }
        boolean confirmedFailure = jobEx.getFailureStage().isFailureConfirmed();
        BrowserJobStateEnum targetState = confirmedFailure
                ? BrowserJobStateEnum.FAILED
                : BrowserJobStateEnum.UNCERTAIN;
        return persistTerminalOutcome(
                jobId,
                operation,
                targetState,
                confirmedFailure,
                safeTruncateError(jobEx.getMessage()),
                null,
                null,
                null,
                null
        );
    }

    /**
     * 将终态结果写入 PostgreSQL {@code browser_job_results} 表；
     * 对于 {@code POST} 任务同时设置 {@code next_callback_at = NOW()} 激活完成回调 Outbox。
     */
    private XhsJobStatusVO persistTerminalOutcome(String jobId,
                                                  BrowserJobOperationEnum operation,
                                                  BrowserJobStateEnum terminalState,
                                                  Boolean failureConfirmed,
                                                  String errorMessage,
                                                  String successMessage,
                                                  String publishedUrl,
                                                  String noteId,
                                                  XhsJobStatusVO.ScreenshotResultMeta screenshotMeta) {
        Instant now = Instant.now();
        Map<String, Object> dataMap = new LinkedHashMap<>();
        dataMap.put(XhsWorkerConstants.DATA_KEY_OPERATION, operation.getCode());
        if (successMessage != null && !successMessage.isBlank()) {
            dataMap.put(XhsWorkerConstants.DATA_KEY_MESSAGE, successMessage);
        }
        if (failureConfirmed != null) {
            dataMap.put(XhsWorkerConstants.DATA_KEY_FAILURE_CONFIRMED, failureConfirmed);
        }
        if (publishedUrl != null && !publishedUrl.isBlank()) {
            dataMap.put(XhsWorkerConstants.DATA_KEY_PUBLISHED_URL, publishedUrl);
            dataMap.put(XhsWorkerConstants.DATA_KEY_URL, publishedUrl);
        }
        if (noteId != null && !noteId.isBlank()) {
            dataMap.put(XhsWorkerConstants.DATA_KEY_NOTE_ID, noteId);
        }
        if (operation == BrowserJobOperationEnum.POST && terminalState == BrowserJobStateEnum.SUCCEEDED) {
            Map<String, Object> nestedResult = new LinkedHashMap<>();
            nestedResult.put(XhsWorkerConstants.DATA_KEY_SUCCESS, Boolean.TRUE);
            if (publishedUrl != null) {
                nestedResult.put(XhsWorkerConstants.DATA_KEY_URL, publishedUrl);
            }
            if (noteId != null) {
                nestedResult.put(XhsWorkerConstants.DATA_KEY_NOTE_ID, noteId);
            }
            dataMap.put(XhsWorkerConstants.DATA_KEY_RESULT, nestedResult);
        }
        if (screenshotMeta != null) {
            dataMap.put(XhsWorkerConstants.DATA_KEY_SCREENSHOT_READY, screenshotMeta.isScreenshotReady());
            dataMap.put(XhsWorkerConstants.DATA_KEY_SIZE_BYTES, screenshotMeta.getSizeBytes());
            dataMap.put(XhsWorkerConstants.DATA_KEY_SHA256, screenshotMeta.getSha256());
            dataMap.put(XhsWorkerConstants.DATA_KEY_WIDTH, screenshotMeta.getWidth());
            dataMap.put(XhsWorkerConstants.DATA_KEY_HEIGHT, screenshotMeta.getHeight());
            dataMap.put(XhsWorkerConstants.DATA_KEY_CANONICAL_URL, screenshotMeta.getCanonicalUrl());
            dataMap.put(XhsWorkerConstants.DATA_KEY_AUTHOR_USERNAME, screenshotMeta.getAuthorUsername());
            if (screenshotMeta.getCapturedAt() != null) {
                dataMap.put(XhsWorkerConstants.DATA_KEY_CAPTURED_AT, screenshotMeta.getCapturedAt().toString());
            }
            dataMap.put(XhsWorkerConstants.DATA_KEY_ARTIFACT_FILE, jobId + XhsWorkerConstants.PNG_EXTENSION);
        }

        BrowserJobResultEntity updateEntity = new BrowserJobResultEntity();
        updateEntity.setNamespace(XhsConstants.NAMESPACE_XHS);
        updateEntity.setJobId(jobId);
        updateEntity.setState(terminalState.getCode());
        updateEntity.setData(jsonComponent.toJson(dataMap));
        updateEntity.setError(safeTruncateError(errorMessage));
        updateEntity.setCompletedAt(now);
        updateEntity.setUpdatedAt(now);
        updateEntity.setCallbackAttempts(0);
        updateEntity.setCallbackDeliveredAt(null);
        // 仅图文发布（POST）任务需要向主后端发起异步完成对账回调
        updateEntity.setNextCallbackAt(operation == BrowserJobOperationEnum.POST ? now : null);

        jobResultMapper.finishJobResult(updateEntity, KNOWN_DEFINITE_STATES);

        BrowserJobResultEntity refreshed = jobResultMapper.selectByNamespaceAndJobId(
                XhsConstants.NAMESPACE_XHS, jobId
        );
        if (refreshed != null) {
            return toJobStatusVO(refreshed);
        }
        return XhsJobStatusVO.builder()
                .jobId(jobId)
                .namespace(XhsConstants.NAMESPACE_XHS)
                .state(terminalState.getCode())
                .failureConfirmed(failureConfirmed)
                .message(successMessage)
                .publishedUrl(publishedUrl)
                .noteId(noteId)
                .error(safeTruncateError(errorMessage))
                .screenshotMeta(screenshotMeta)
                .build();
    }

    // ==================== 凭据解密、图片落盘、幂等指纹与状态转换辅助方法 ====================

    /**
     * 读取并解密指定管理员持久化在 PostgreSQL 中的小红书 Cookie 凭据（发生在点击发布之前，异常均属于明确失败）
     */
    private DecryptedXhsCookies loadAndDecryptAdminCookies(Integer adminId) {
        XiaohongshuCredentialEntity credential = credentialMapper.selectByAdminId(adminId);
        if (credential == null
                || credential.getEncryptedA1() == null
                || credential.getEncryptedWebSession() == null) {
            throw new XhsJobExecutionException(
                    XhsFailureStageEnum.PRE_SUBMIT,
                    "当前管理员尚未配置小红书登录凭据，请先在后台保存 Cookie 登录态"
            );
        }
        try {
            String a1 = cipherComponent.decrypt(credential.getEncryptedA1());
            String webSession = cipherComponent.decrypt(credential.getEncryptedWebSession());
            int version = credential.getVersion() != null ? credential.getVersion() : 1;
            return new DecryptedXhsCookies(a1, webSession, version);
        } catch (Exception ex) {
            throw new XhsJobExecutionException(
                    XhsFailureStageEnum.PRE_SUBMIT,
                    "小红书加密登录凭据解密失败，尚未执行发布，请检查加密密钥配置或重新保存登录态",
                    ex
            );
        }
    }

    private Path prepareUploadDirectory(String jobId) {
        Path baseUploadsDir = Paths.get(workerProperties.getArtifactTempDir(), XhsWorkerConstants.UPLOADS_SUB_DIR)
                .toAbsolutePath().normalize();
        Path jobDir = baseUploadsDir.resolve(jobId).normalize();
        if (!jobDir.startsWith(baseUploadsDir)) {
            throw new BusinessException(ErrorCodeEnum.BAD_REQUEST, "非法的任务上传目录路径");
        }
        try {
            Files.createDirectories(jobDir);
            return jobDir;
        } catch (IOException ex) {
            throw new XhsJobExecutionException(
                    XhsFailureStageEnum.PRE_SUBMIT,
                    "创建临时上传图片目录失败",
                    ex
            );
        }
    }

    private List<Path> decodeRequestImagesToFiles(Path jobUploadDir,
                                                  List<XhsJobSubmitRequestDTO.EncodedImageFileDTO> images) {
        List<Path> writtenFiles = new ArrayList<>(images.size());
        for (int index = 0; index < images.size(); index++) {
            XhsJobSubmitRequestDTO.EncodedImageFileDTO img = images.get(index);
            if (img == null || img.getBase64Content() == null || img.getBase64Content().isBlank()) {
                throw new XhsJobExecutionException(
                        XhsFailureStageEnum.PRE_SUBMIT,
                        "第 " + (index + 1) + " 张上传图片的 Base64 内容为空，尚未点击发布"
                );
            }
            byte[] decodedBytes;
            try {
                decodedBytes = Base64.getDecoder().decode(stripOptionalDataUriPrefix(img.getBase64Content()));
            } catch (IllegalArgumentException ex) {
                throw new XhsJobExecutionException(
                        XhsFailureStageEnum.PRE_SUBMIT,
                        "第 " + (index + 1) + " 张上传图片 Base64 解码失败，尚未点击发布",
                        ex
                );
            }
            if (decodedBytes.length == 0) {
                throw new XhsJobExecutionException(
                        XhsFailureStageEnum.PRE_SUBMIT,
                        "第 " + (index + 1) + " 张上传图片字节为空，尚未点击发布"
                );
            }
            String extension = inferSafeImageExtension(img.getFileName(), img.getContentType());
            Path targetFile = jobUploadDir.resolve(String.format("image-%02d%s", index + 1, extension)).normalize();
            if (!targetFile.startsWith(jobUploadDir)) {
                throw new XhsJobExecutionException(XhsFailureStageEnum.PRE_SUBMIT, "非法的上传图片文件名");
            }
            try {
                Files.write(targetFile, decodedBytes);
            } catch (IOException ex) {
                throw new XhsJobExecutionException(
                        XhsFailureStageEnum.PRE_SUBMIT,
                        "写入本地临时图片文件失败，尚未点击发布",
                        ex
                );
            }
            writtenFiles.add(targetFile);
        }
        return writtenFiles;
    }

    private String stripOptionalDataUriPrefix(String rawBase64) {
        String trimmed = rawBase64.trim();
        int commaIndex = trimmed.indexOf(',');
        if (trimmed.startsWith("data:") && commaIndex > 0) {
            return trimmed.substring(commaIndex + 1).trim();
        }
        return trimmed;
    }

    private String inferSafeImageExtension(String fileName, String contentType) {
        if (fileName != null) {
            String lowerName = fileName.trim().toLowerCase(Locale.ROOT);
            for (String allowed : List.of(".png", ".jpg", ".jpeg", ".webp", ".heic")) {
                if (lowerName.endsWith(allowed)) {
                    return allowed;
                }
            }
        }
        if (contentType != null) {
            String lowerType = contentType.trim().toLowerCase(Locale.ROOT);
            if (lowerType.contains("png")) {
                return ".png";
            }
            if (lowerType.contains("webp")) {
                return ".webp";
            }
            if (lowerType.contains("heic")) {
                return ".heic";
            }
        }
        return XhsWorkerConstants.DEFAULT_IMAGE_EXTENSION;
    }

    private Path resolveScreenshotFilePath(String validatedJobId) {
        Path screenshotsRoot = Paths.get(
                        workerProperties.getArtifactTempDir(),
                        XhsWorkerConstants.SCREENSHOTS_SUB_DIR
                )
                .toAbsolutePath()
                .normalize();
        Path target = screenshotsRoot.resolve(validatedJobId + XhsWorkerConstants.PNG_EXTENSION).normalize();
        if (!target.startsWith(screenshotsRoot)) {
            throw new BusinessException(ErrorCodeEnum.BAD_REQUEST, "非法的截图任务标识");
        }
        return target;
    }

    private String normalizeAndValidateJobId(String jobId) {
        if (jobId == null || jobId.isBlank()) {
            throw new BusinessException(ErrorCodeEnum.BAD_REQUEST, "job_id 不能为空");
        }
        String trimmed = jobId.trim();
        if (!JOB_ID_PATTERN.matcher(trimmed).matches()) {
            throw new BusinessException(ErrorCodeEnum.BAD_REQUEST, "job_id 格式不合法，仅允许 1~64 位字母、数字、下划线或连字符");
        }
        return trimmed;
    }

    private BrowserJobOperationEnum parseOperation(String operationCode) {
        if (operationCode == null || operationCode.isBlank()) {
            throw new BusinessException(ErrorCodeEnum.BAD_REQUEST, "浏览器任务 operation 不能为空");
        }
        try {
            return BrowserJobOperationEnum.fromCode(operationCode.trim());
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(ErrorCodeEnum.BAD_REQUEST, ex.getMessage());
        }
    }

    private Integer resolveEffectiveAdminId(BrowserJobOperationEnum operation, Integer adminId) {
        if (operation == BrowserJobOperationEnum.X_SCREENSHOT) {
            return adminId != null ? adminId : XhsConstants.PUBLIC_BROWSER_ADMIN_ID;
        }
        if (adminId == null || adminId <= 0) {
            throw new BusinessException(ErrorCodeEnum.BAD_REQUEST, "小红书登录与发布任务必须提供有效的 admin_id");
        }
        return adminId;
    }

    private void validateOperationParameters(BrowserJobOperationEnum operation, XhsJobSubmitRequestDTO request) {
        if (operation == BrowserJobOperationEnum.POST) {
            if (request.getTitle() == null || request.getTitle().isBlank()) {
                throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "小红书笔记标题不能为空");
            }
            if (request.getTitle().trim().length() > XhsConstants.NOTE_TITLE_MAX_LENGTH) {
                throw new BusinessException(
                        ErrorCodeEnum.UNPROCESSABLE_ENTITY,
                        "小红书笔记标题不能超过 " + XhsConstants.NOTE_TITLE_MAX_LENGTH + " 个字符"
                );
            }
            if (request.getContent() != null && request.getContent().length() > XhsConstants.NOTE_CONTENT_MAX_LENGTH) {
                throw new BusinessException(
                        ErrorCodeEnum.UNPROCESSABLE_ENTITY,
                        "小红书笔记正文不能超过 " + XhsConstants.NOTE_CONTENT_MAX_LENGTH + " 个字符"
                );
            }
            if (request.getImages() == null || request.getImages().isEmpty()) {
                throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "小红书图文发布至少需要上传 1 张图片");
            }
            if (request.getImages().size() > XhsConstants.NOTE_MAX_IMAGES) {
                throw new BusinessException(
                        ErrorCodeEnum.UNPROCESSABLE_ENTITY,
                        "小红书单篇图文最多支持 " + XhsConstants.NOTE_MAX_IMAGES + " 张图片"
                );
            }
        } else if (operation == BrowserJobOperationEnum.X_SCREENSHOT) {
            if (request.getTweetId() == null || request.getTweetId().isBlank()
                    || request.getUsername() == null || request.getUsername().isBlank()) {
                throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "X 原帖截图任务必须提供 tweet_id 与 username");
            }
        }
    }

    /**
     * 计算请求的确定性 SHA-256 幂等指纹（涵盖操作类型、归属管理员、核心参数及每张图片内容摘要）
     */
    private String computeRequestFingerprint(BrowserJobOperationEnum operation,
                                             Integer adminId,
                                             XhsJobSubmitRequestDTO request) {
        StringBuilder raw = new StringBuilder(256);
        raw.append(operation.getCode()).append('|')
                .append(adminId).append('|')
                .append(Objects.toString(request.getTitle(), "")).append('|')
                .append(Objects.toString(request.getContent(), "")).append('|')
                .append(Objects.toString(request.getTweetId(), "")).append('|')
                .append(Objects.toString(request.getUsername(), "")).append('|')
                .append(Objects.toString(request.getExpectedText(), "")).append('|')
                .append(Objects.toString(request.getExpectedMediaCount(), "0"));
        if (request.getImages() != null) {
            for (XhsJobSubmitRequestDTO.EncodedImageFileDTO img : request.getImages()) {
                raw.append('|');
                if (img != null) {
                    raw.append(Objects.toString(img.getFileName(), "")).append(':')
                            .append(cipherComponent.sha256Hex(Objects.toString(img.getBase64Content(), "")));
                }
            }
        }
        return cipherComponent.sha256Hex(raw.toString());
    }

    private void verifyIdempotentRequestMatch(BrowserJobResultEntity existing,
                                              Integer effectiveAdminId,
                                              String fingerprint) {
        if (!Objects.equals(existing.getAdminId(), effectiveAdminId)
                || !Objects.equals(existing.getFingerprint(), fingerprint)) {
            throw new BusinessException(
                    ErrorCodeEnum.CONFLICT,
                    "任务 ID [" + existing.getJobId() + "] 已被其他不同请求参数占用，禁止复用"
            );
        }
    }

    private XhsJobStatusVO resolveExistingJobResponse(BrowserJobResultEntity existing,
                                                      BrowserJobOperationEnum operation,
                                                      boolean syncWait) {
        if (syncWait && BrowserJobStateEnum.RUNNING.getCode().equals(existing.getState())) {
            CompletableFuture<XhsJobStatusVO> inflight = inflightJobs.get(existing.getJobId());
            if (inflight != null) {
                return awaitInflightFuture(existing.getJobId(), operation, inflight);
            }
        }
        return toJobStatusVO(existing);
    }

    private XhsJobStatusVO awaitInflightFuture(String jobId,
                                               BrowserJobOperationEnum operation,
                                               CompletableFuture<XhsJobStatusVO> future) {
        try {
            return future.get(workerProperties.normalizedJobTimeoutSeconds(), TimeUnit.SECONDS);
        } catch (TimeoutException ex) {
            BrowserJobResultEntity latest = jobResultMapper.selectByNamespaceAndJobId(
                    XhsConstants.NAMESPACE_XHS, jobId
            );
            if (latest != null && BrowserJobStateEnum.fromCode(latest.getState()).isTerminal()) {
                return toJobStatusVO(latest);
            }
            if (operation == BrowserJobOperationEnum.POST) {
                return XhsJobStatusVO.builder()
                        .jobId(jobId)
                        .namespace(XhsConstants.NAMESPACE_XHS)
                        .state(BrowserJobStateEnum.UNCERTAIN.getCode())
                        .failureConfirmed(Boolean.FALSE)
                        .error("同步等待小红书发布结果超时，后台浏览器仍在完成最终状态确认并写入数据库，请勿重复发布")
                        .build();
            }
            return XhsJobStatusVO.builder()
                    .jobId(jobId)
                    .namespace(XhsConstants.NAMESPACE_XHS)
                    .state(BrowserJobStateEnum.FAILED.getCode())
                    .failureConfirmed(Boolean.TRUE)
                    .error("等待浏览器任务执行超时")
                    .build();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new BusinessException(ErrorCodeEnum.SERVICE_UNAVAILABLE, "同步等待浏览器任务结果被中断");
        } catch (ExecutionException ex) {
            BrowserJobResultEntity latest = jobResultMapper.selectByNamespaceAndJobId(
                    XhsConstants.NAMESPACE_XHS, jobId
            );
            if (latest != null) {
                return toJobStatusVO(latest);
            }
            throw new BusinessException(ErrorCodeEnum.INTERNAL_ERROR, "浏览器任务执行异常");
        }
    }

    /**
     * 将持久化实体反序列化组装为契约视图对象 {@link XhsJobStatusVO}
     */
    private XhsJobStatusVO toJobStatusVO(BrowserJobResultEntity entity) {
        Map<String, Object> dataMap = jsonComponent.toMapOrEmpty(entity.getData());
        BrowserJobStateEnum stateEnum = BrowserJobStateEnum.fromCode(entity.getState());

        Boolean failureConfirmed = null;
        Object rawConfirmed = dataMap.get(XhsWorkerConstants.DATA_KEY_FAILURE_CONFIRMED);
        if (rawConfirmed instanceof Boolean boolVal) {
            failureConfirmed = boolVal;
        } else if (stateEnum == BrowserJobStateEnum.FAILED) {
            failureConfirmed = Boolean.TRUE;
        } else if (stateEnum == BrowserJobStateEnum.UNCERTAIN) {
            failureConfirmed = Boolean.FALSE;
        }

        String publishedUrl = asNullableString(dataMap.get(XhsWorkerConstants.DATA_KEY_PUBLISHED_URL));
        if (publishedUrl == null) {
            publishedUrl = asNullableString(dataMap.get(XhsWorkerConstants.DATA_KEY_URL));
        }
        String noteId = asNullableString(dataMap.get(XhsWorkerConstants.DATA_KEY_NOTE_ID));
        String message = asNullableString(dataMap.get(XhsWorkerConstants.DATA_KEY_MESSAGE));

        XhsJobStatusVO.ScreenshotResultMeta screenshotMeta = null;
        if (Boolean.TRUE.equals(dataMap.get(XhsWorkerConstants.DATA_KEY_SCREENSHOT_READY))) {
            Instant capturedAt = parseInstantSafely(asNullableString(dataMap.get(XhsWorkerConstants.DATA_KEY_CAPTURED_AT)));
            screenshotMeta = XhsJobStatusVO.ScreenshotResultMeta.builder()
                    .screenshotReady(true)
                    .sizeBytes(asLong(dataMap.get(XhsWorkerConstants.DATA_KEY_SIZE_BYTES)))
                    .sha256(asNullableString(dataMap.get(XhsWorkerConstants.DATA_KEY_SHA256)))
                    .width(asNullableInt(dataMap.get(XhsWorkerConstants.DATA_KEY_WIDTH)))
                    .height(asNullableInt(dataMap.get(XhsWorkerConstants.DATA_KEY_HEIGHT)))
                    .canonicalUrl(asNullableString(dataMap.get(XhsWorkerConstants.DATA_KEY_CANONICAL_URL)))
                    .authorUsername(asNullableString(dataMap.get(XhsWorkerConstants.DATA_KEY_AUTHOR_USERNAME)))
                    .capturedAt(capturedAt != null ? capturedAt : entity.getCompletedAt())
                    .build();
        }

        return XhsJobStatusVO.builder()
                .jobId(entity.getJobId())
                .namespace(entity.getNamespace())
                .state(entity.getState())
                .failureConfirmed(failureConfirmed)
                .message(message)
                .publishedUrl(publishedUrl)
                .noteId(noteId)
                .error(entity.getError())
                .screenshotMeta(screenshotMeta)
                .build();
    }

    private void renewInflightJobLeases() {
        if (inflightJobs.isEmpty()) {
            return;
        }
        Instant now = Instant.now();
        long leaseSeconds = workerProperties.normalizedJobTimeoutSeconds()
                + XhsWorkerConstants.JOB_LEASE_GRACE_SECONDS;
        Instant newExpiry = now.plusSeconds(leaseSeconds);
        for (String jobId : inflightJobs.keySet()) {
            try {
                jobResultMapper.renewRunningLease(
                        XhsConstants.NAMESPACE_XHS,
                        jobId,
                        workerId,
                        BrowserJobStateEnum.RUNNING.getCode(),
                        newExpiry,
                        now
                );
            } catch (Exception ex) {
                log.debug("续期运行中浏览器任务租约暂未成功: jobId={}", jobId);
            }
        }
    }

    private void cleanupExpiredScreenshotFiles() {
        Path screenshotsDir = Paths.get(
                        workerProperties.getArtifactTempDir(),
                        XhsWorkerConstants.SCREENSHOTS_SUB_DIR
                )
                .toAbsolutePath()
                .normalize();
        if (!Files.isDirectory(screenshotsDir)) {
            return;
        }
        Instant cutoff = Instant.now().minusSeconds(XhsWorkerConstants.ARTIFACT_RETENTION_SECONDS);
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(screenshotsDir, "*" + XhsWorkerConstants.PNG_EXTENSION)) {
            for (Path file : stream) {
                try {
                    FileTime modified = Files.getLastModifiedTime(file);
                    if (modified.toInstant().isBefore(cutoff)) {
                        Files.deleteIfExists(file);
                    }
                } catch (IOException ignored) {
                    // 忽略单个过期文件清理异常
                }
            }
        } catch (IOException ignored) {
            // 忽略目录遍历异常
        }
    }

    private void deleteDirectoryQuietly(Path dir) {
        if (dir == null || !Files.exists(dir)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                    // 忽略单个临时文件删除失败
                }
            });
        } catch (IOException ignored) {
            // 忽略目录清理异常
        }
    }

    private boolean checkDatabaseConnectivity() {
        try {
            Integer res = credentialMapper.pingDatabase();
            return res != null && res == 1;
        } catch (Exception ex) {
            // 严禁对外暴露任何含有数据库连接串或账号密码的异常信息
            log.warn("PostgreSQL 就绪探针检测未通过");
            return false;
        }
    }

    private String buildWorkerInstanceId() {
        String host = "worker";
        try {
            host = InetAddress.getLocalHost().getHostName();
        } catch (Exception ignored) {
            // 回退默认主机名
        }
        String shortUuid = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        return NacosConstants.XHS_WORKER_SERVICE_NAME + "-" + host + "-" + shortUuid;
    }

    private String safeTruncateError(String error) {
        if (error == null || error.isBlank()) {
            return null;
        }
        String trimmed = error.trim();
        return trimmed.length() <= XhsWorkerConstants.MAX_ERROR_MESSAGE_LENGTH
                ? trimmed
                : trimmed.substring(0, XhsWorkerConstants.MAX_ERROR_MESSAGE_LENGTH);
    }

    private String asNullableString(Object value) {
        if (value == null) {
            return null;
        }
        String str = value.toString();
        return str.isBlank() ? null : str;
    }

    private long asLong(Object value) {
        if (value instanceof Number num) {
            return num.longValue();
        }
        return 0L;
    }

    private Integer asNullableInt(Object value) {
        if (value instanceof Number num) {
            return num.intValue();
        }
        return null;
    }

    private Instant parseInstantSafely(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(value);
        } catch (Exception ex) {
            return null;
        }
    }

    /**
     * 解密后的管理员小红书 Cookie 内部载体
     */
    private record DecryptedXhsCookies(String a1, String webSession, int version) {
    }
}
