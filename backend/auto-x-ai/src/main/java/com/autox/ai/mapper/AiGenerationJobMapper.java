package com.autox.ai.mapper;

import com.autox.ai.entity.AiGenerationAttemptEntity;
import com.autox.ai.entity.AiGenerationJobEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * AI 草稿生成任务与尝试记录 Mapper 接口（SQL 定义位于 resources/mapper/ai/AiGenerationJobMapper.xml）
 */
@Mapper
public interface AiGenerationJobMapper extends BaseMapper<AiGenerationJobEntity> {

    int insertJobIdempotent(AiGenerationJobEntity entity);

    int updateJobResultWithJson(AiGenerationJobEntity entity);

    AiGenerationJobEntity claimOneDueJob(@Param("now") Instant now,
                                         @Param("leaseUntil") Instant leaseUntil,
                                         @Param("claimToken") String claimToken,
                                         @Param("claimedBy") String claimedBy);

    List<Map<String, Object>> aggregateStatsByTask(@Param("taskId") Long taskId);

    long sumLifetimeAttemptsByTask(@Param("taskId") Long taskId);

    long countPendingOldVersionJobs(@Param("taskId") Long taskId, @Param("latestVersion") int latestVersion);

    int cancelPendingOldVersionJobs(@Param("taskId") Long taskId,
                                    @Param("latestVersion") int latestVersion,
                                    @Param("now") Instant now);

    long countExistingByTaskAndTweets(@Param("taskId") Long taskId, @Param("tweetIds") List<Long> tweetIds);

    int insertAttempt(AiGenerationAttemptEntity entity);

    int updateAttempt(AiGenerationAttemptEntity entity);

    List<AiGenerationAttemptEntity> selectAttemptsByJob(@Param("jobId") Long jobId,
                                                        @Param("offset") int offset,
                                                        @Param("limit") int limit);

    long countAttemptsByJob(@Param("jobId") Long jobId);
}
