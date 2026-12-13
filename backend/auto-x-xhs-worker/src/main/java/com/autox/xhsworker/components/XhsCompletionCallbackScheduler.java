package com.autox.xhsworker.components;

import com.autox.api.dto.XhsCompletionNotifyDTO;
import com.autox.api.feign.BackendCallbackFeignClient;
import com.autox.common.components.JsonComponent;
import com.autox.common.constant.XhsConstants;
import com.autox.common.enums.BrowserJobOperationEnum;
import com.autox.common.enums.BrowserJobStateEnum;
import com.autox.xhsworker.constant.XhsWorkerConstants;
import com.autox.xhsworker.entity.BrowserJobResultEntity;
import com.autox.xhsworker.mapper.BrowserJobResultMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 小红书异步任务持久结果恢复与完成回调定时调度器组件
 * <p>
 * 核心可靠性与幂等设计意图：
 * 1. 先落库后回调（Transactional Outbox 模式）：任务到达终态（{@code succeeded} / {@code failed} / {@code uncertain}）后，
 *    结果已持久化在 PostgreSQL {@code browser_job_results} 表中，并将 {@code next_callback_at} 设为当前时刻；
 * 2. 零伪造通知体：回调请求体 {@link XhsCompletionNotifyDTO} 仅传递 {@code jobId} 与 {@code workerId}，
 *    主后端服务收到回调后直接从共享 PostgreSQL 读取权威结果并执行幂等状态流转；
 * 3. 指数退避重试：每 5 秒扫描一次 {@code callback_delivered_at IS NULL AND next_callback_at <= NOW()} 的终态记录；
 *    若主后端因重启或网络抖动暂时不可达，按 {@code min(300, 2^min(attempts, 8))} 秒更新 {@code next_callback_at}，
 *    确保网络恢复后自动补送达且不产生回调风暴；
 * 4. 孤儿租约恢复：活跃执行中的任务每 15 秒续期一次租约；若某实例发生 OOM 或进程崩溃导致 {@code lease_expires_at} 过期，
 *    本调度器通过 {@code FOR UPDATE SKIP LOCKED} 公平领取过期运行记录：对于发布任务（{@code post}）因无法排除崩溃前已点击发布，
 *    安全收敛至 {@code uncertain} 并触发回调通知主后端人工对账；对于登录与原帖截图任务则收敛为明确失败。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class XhsCompletionCallbackScheduler {

    private static final List<String> TERMINAL_STATES = List.of(
            BrowserJobStateEnum.SUCCEEDED.getCode(),
            BrowserJobStateEnum.FAILED.getCode(),
            BrowserJobStateEnum.UNCERTAIN.getCode()
    );

    private static final List<String> KNOWN_DEFINITE_STATES = List.of(
            BrowserJobStateEnum.SUCCEEDED.getCode(),
            BrowserJobStateEnum.FAILED.getCode()
    );

    private final BrowserJobResultMapper browserJobResultMapper;
    private final BackendCallbackFeignClient backendCallbackFeignClient;
    private final JsonComponent jsonComponent;

    /**
     * 每 5 秒执行一轮过期运行租约恢复与待送达完成回调投递
     */
    @Scheduled(
            fixedDelay = XhsWorkerConstants.CALLBACK_SCAN_INTERVAL_MS,
            initialDelay = XhsWorkerConstants.CALLBACK_SCAN_INTERVAL_MS
    )
    public void scanAndDeliverCompletionCallbacks() {
        try {
            recoverOrphanedExpiredRunningJobs();
        } catch (Exception ex) {
            log.warn("扫描恢复过期浏览器任务租约时发生异常，将在下一周期重试: {}", ex.getMessage());
        }

        try {
            deliverDueCallbacksBatch();
        } catch (Exception ex) {
            log.warn("扫描待回调小红书终态任务列表时发生异常，将在下一周期重试: {}", ex.getMessage());
        }
    }

    /**
     * 将租约已过期（进程异常退出遗留）的 running 任务安全收敛至终态
     */
    private void recoverOrphanedExpiredRunningJobs() {
        Instant now = Instant.now();
        Instant nextRecoveryWindow = now.plusSeconds(XhsWorkerConstants.JOB_LEASE_GRACE_SECONDS);
        List<BrowserJobResultEntity> expiredRows = browserJobResultMapper.claimExpiredRunningJobs(
                XhsConstants.NAMESPACE_XHS,
                BrowserJobStateEnum.RUNNING.getCode(),
                now,
                nextRecoveryWindow,
                XhsWorkerConstants.CALLBACK_BATCH_LIMIT
        );
        if (expiredRows == null || expiredRows.isEmpty()) {
            return;
        }

        for (BrowserJobResultEntity row : expiredRows) {
            Map<String, Object> parsedData = new HashMap<>(jsonComponent.toMapOrEmpty(row.getData()));
            String operationCode = Objects.toString(
                    parsedData.get(XhsWorkerConstants.DATA_KEY_OPERATION),
                    BrowserJobOperationEnum.POST.getCode()
            );
            boolean isPostOperation = BrowserJobOperationEnum.POST.getCode().equalsIgnoreCase(operationCode);

            BrowserJobResultEntity update = new BrowserJobResultEntity();
            update.setNamespace(row.getNamespace());
            update.setJobId(row.getJobId());
            update.setCompletedAt(now);
            update.setUpdatedAt(now);
            update.setCallbackAttempts(0);
            update.setCallbackDeliveredAt(null);

            if (isPostOperation) {
                parsedData.put(XhsWorkerConstants.DATA_KEY_FAILURE_CONFIRMED, Boolean.FALSE);
                update.setState(BrowserJobStateEnum.UNCERTAIN.getCode());
                update.setError("执行器任务租约已过期（可能发生服务重启或进程中断），未取得平台明确发布结果，请勿自动重发");
                update.setNextCallbackAt(now);
            } else {
                parsedData.put(XhsWorkerConstants.DATA_KEY_FAILURE_CONFIRMED, Boolean.TRUE);
                update.setState(BrowserJobStateEnum.FAILED.getCode());
                update.setError("执行器任务租约已过期，操作未完成");
                update.setNextCallbackAt(null);
            }
            update.setData(jsonComponent.toJson(parsedData));
            browserJobResultMapper.finishJobResult(update, KNOWN_DEFINITE_STATES);
            log.warn("已恢复租约过期的孤儿浏览器任务: jobId={}, operation={}, targetState={}",
                    row.getJobId(), operationCode, update.getState());
        }
    }

    /**
     * 批量投递所有到期且尚未送达主后端的小红书终态完成回调
     */
    private void deliverDueCallbacksBatch() {
        Instant now = Instant.now();
        List<BrowserJobResultEntity> dueJobs = browserJobResultMapper.selectDueCompletionCallbacks(
                XhsConstants.NAMESPACE_XHS,
                TERMINAL_STATES,
                now,
                XhsWorkerConstants.CALLBACK_BATCH_LIMIT
        );
        if (dueJobs == null || dueJobs.isEmpty()) {
            return;
        }

        for (BrowserJobResultEntity job : dueJobs) {
            deliverSingleCallback(job);
        }
    }

    /**
     * 通过 OpenFeign + Nacos 向主后端发送单条任务完成通知，失败时按指数退避推迟下次回调时间（封顶 300 秒）
     */
    private void deliverSingleCallback(BrowserJobResultEntity job) {
        String jobId = job.getJobId();
        XhsCompletionNotifyDTO notifyBody = XhsCompletionNotifyDTO.builder()
                .jobId(jobId)
                .workerId(job.getWorkerId())
                .build();
        try {
            backendCallbackFeignClient.notifyXhsJobCompletion(jobId, notifyBody);
            browserJobResultMapper.markCallbackDelivered(
                    XhsConstants.NAMESPACE_XHS,
                    jobId,
                    Instant.now()
            );
            log.info("小红书任务完成回调已成功送达主后端: jobId={}, state={}", jobId, job.getState());
        } catch (Exception ex) {
            int nextAttemptNumber = (job.getCallbackAttempts() == null ? 0 : job.getCallbackAttempts()) + 1;
            int cappedExponent = Math.min(nextAttemptNumber, XhsWorkerConstants.CALLBACK_MAX_EXPONENT);
            long backoffSeconds = Math.min(
                    XhsWorkerConstants.CALLBACK_MAX_BACKOFF_SECONDS,
                    1L << cappedExponent
            );
            Instant retryNow = Instant.now();
            Instant nextCallbackAt = retryNow.plusSeconds(backoffSeconds);
            browserJobResultMapper.markCallbackRetry(
                    XhsConstants.NAMESPACE_XHS,
                    jobId,
                    nextCallbackAt,
                    retryNow
            );
            log.warn("小红书完成回调主后端暂不可达，已按指数退避计划重试: jobId={}, state={}, attempt={}, backoffSeconds={}",
                    jobId, job.getState(), nextAttemptNumber, backoffSeconds);
        }
    }
}
