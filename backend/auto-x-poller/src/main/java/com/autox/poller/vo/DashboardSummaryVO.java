package com.autox.poller.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

/**
 * 仪表盘业务概览响应 VO（首版已去除主机与服务监控指标）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DashboardSummaryVO {

    private Instant generatedAt;

    private CountsSummary counts;

    private PollingSummary polling;

    private List<TweetVO> recentTweets;

    private List<PollingRunVO> recentRuns;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CountsSummary {
        private long monitoredUsers;
        private long activeUsers;
        private long pausedUsers;
        private long tweets;
        private long tweetsLast24h;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PollingSummary {
        private long runsLast24h;
        private long successfulRunsLast24h;
        private long failedRunsLast24h;
        private double successRate;
        private long dueUsers;
    }
}
