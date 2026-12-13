package com.autox.ai.components;

import com.autox.ai.entity.AiDataSourceEntity;
import com.autox.ai.mapper.AiDataSourceMapper;
import com.autox.ai.mapper.AiGenerationJobMapper;
import com.autox.common.constant.CommonConstants;
import com.autox.common.enums.VerificationStatusEnum;
import com.autox.skill.components.ListenTaskJobPort;
import com.autox.skill.vo.SkillResponsesVO;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 监听任务与 AI 生成任务跨模块桥接端口实现类
 * 为 auto-x-skill 模块提供 AI 数据源配置概览及任务统计、旧版本队列取消能力
 */
@Component
public class ListenTaskJobPortImpl implements ListenTaskJobPort {

    private final AiDataSourceMapper dataSourceMapper;
    private final AiGenerationJobMapper jobMapper;

    public ListenTaskJobPortImpl(AiDataSourceMapper dataSourceMapper,
                                 AiGenerationJobMapper jobMapper) {
        this.dataSourceMapper = dataSourceMapper;
        this.jobMapper = jobMapper;
    }

    @Override
    public AiDataSourceBrief getAiDataSourceBrief() {
        AiDataSourceEntity ds = dataSourceMapper.selectById(CommonConstants.SINGLETON_CONFIG_ID);
        if (ds == null) {
            return new AiDataSourceBrief(false, false, null, null, null, VerificationStatusEnum.UNVERIFIED.getCode());
        }
        boolean ready = !VerificationStatusEnum.INVALID.getCode().equalsIgnoreCase(ds.getVerificationStatus());
        return new AiDataSourceBrief(
                true,
                ready,
                ds.getName(),
                ds.getModel(),
                ds.getBaseUrl(),
                ds.getVerificationStatus()
        );
    }

    @Override
    public SkillResponsesVO.ListenTaskStatsVO queryListenTaskStats(Long taskId) {
        List<Map<String, Object>> rows = jobMapper.aggregateStatsByTask(taskId);
        long queued = 0;
        long running = 0;
        long retryWait = 0;
        long succeeded = 0;
        long failed = 0;
        long cancelled = 0;

        for (Map<String, Object> row : rows) {
            String status = String.valueOf(row.get("status"));
            long cnt = row.get("cnt") instanceof Number n ? n.longValue() : 0L;
            switch (status) {
                case "queued" -> queued += cnt;
                case "running" -> running += cnt;
                case "retry_wait" -> retryWait += cnt;
                case "succeeded" -> succeeded += cnt;
                case "failed" -> failed += cnt;
                case "cancelled" -> cancelled += cnt;
                default -> {
                }
            }
        }
        long matched = queued + running + retryWait + succeeded + failed + cancelled;
        long lifetimeAttempts = jobMapper.sumLifetimeAttemptsByTask(taskId);
        return SkillResponsesVO.ListenTaskStatsVO.builder()
                .matched(matched)
                .queued(queued)
                .running(running)
                .retryWait(retryWait)
                .succeeded(succeeded)
                .failed(failed)
                .cancelled(cancelled)
                .lifetimeAttempts(lifetimeAttempts)
                .build();
    }

    @Override
    public long countPendingOldSnapshotJobs(Long taskId, int latestConfigVersion) {
        return jobMapper.countPendingOldVersionJobs(taskId, latestConfigVersion);
    }

    @Override
    public int cancelPendingOldSnapshotJobs(Long taskId, int latestConfigVersion) {
        return jobMapper.cancelPendingOldVersionJobs(taskId, latestConfigVersion, Instant.now());
    }

    @Override
    public long countExistingJobsForTaskAndTweets(Long taskId, List<Long> tweetDbIds) {
        if (tweetDbIds == null || tweetDbIds.isEmpty()) {
            return 0L;
        }
        return jobMapper.countExistingByTaskAndTweets(taskId, tweetDbIds);
    }
}
