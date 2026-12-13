package com.autox.skill.components;

import com.autox.skill.vo.SkillResponsesVO;

import java.util.List;

/**
 * 监听任务与 AI 生成任务跨模块桥接端口接口（面向接口编程，依赖倒置）
 * 由 auto-x-ai 模块实现并注入 Spring 容器，使 auto-x-skill 模块无需反向依赖 auto-x-ai 即可获取任务统计与数据源状态
 */
public interface ListenTaskJobPort {

    /**
     * 查询当前全局 AI 数据源简要状态
     */
    AiDataSourceBrief getAiDataSourceBrief();

    /**
     * 统计指定监听任务的生成记录各项状态计数（taskId 为 null 时统计全局汇总）
     */
    SkillResponsesVO.ListenTaskStatsVO queryListenTaskStats(Long taskId);

    /**
     * 统计某监听任务当前处于排队或待重试且配置版本小于最新版本的旧快照任务数量
     */
    long countPendingOldSnapshotJobs(Long taskId, int latestConfigVersion);

    /**
     * 取消指定监听任务下低于最新配置版本的所有排队中旧任务
     */
    int cancelPendingOldSnapshotJobs(Long taskId, int latestConfigVersion);

    /**
     * 判断给定推文 ID 集合中已存在该任务生成记录的数量
     */
    long countExistingJobsForTaskAndTweets(Long taskId, List<Long> tweetDbIds);

    record AiDataSourceBrief(boolean configured, boolean ready, String name, String model, String baseUrl, String verificationStatus) {
    }
}
