package com.autox.poller.service.impl;

import com.autox.poller.entity.MonitoredUserEntity;
import com.autox.poller.enums.PollRunStatusEnum;
import com.autox.poller.mapper.MonitoredUserMapper;
import com.autox.poller.mapper.PollingLogMapper;
import com.autox.poller.mapper.TweetMapper;
import com.autox.poller.service.DashboardService;
import com.autox.poller.service.PollingLogService;
import com.autox.poller.service.TweetService;
import com.autox.poller.vo.DashboardSummaryVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

/**
 * 仪表盘概览聚合服务实现类
 * 汇总监听账号总数、活跃/暂停数、24 小时新采集推文数、轮询成功率趋势与最近动态（首版不包含服务器监控采样）
 */
@Service
public class DashboardServiceImpl implements DashboardService {

    private final MonitoredUserMapper monitoredUserMapper;
    private final TweetMapper tweetMapper;
    private final PollingLogMapper pollingLogMapper;
    private final TweetService tweetService;
    private final PollingLogService pollingLogService;

    public DashboardServiceImpl(MonitoredUserMapper monitoredUserMapper,
                                TweetMapper tweetMapper,
                                PollingLogMapper pollingLogMapper,
                                TweetService tweetService,
                                PollingLogService pollingLogService) {
        this.monitoredUserMapper = monitoredUserMapper;
        this.tweetMapper = tweetMapper;
        this.pollingLogMapper = pollingLogMapper;
        this.tweetService = tweetService;
        this.pollingLogService = pollingLogService;
    }

    @Override
    public DashboardSummaryVO getSummary() {
        Instant now = Instant.now();
        Instant since24h = now.minus(Duration.ofHours(24));

        long totalUsers = monitoredUserMapper.selectCount(new LambdaQueryWrapper<MonitoredUserEntity>()
                .isNull(MonitoredUserEntity::getArchivedAt));
        long activeUsers = monitoredUserMapper.selectCount(new LambdaQueryWrapper<MonitoredUserEntity>()
                .isNull(MonitoredUserEntity::getArchivedAt)
                .eq(MonitoredUserEntity::getIsActive, Boolean.TRUE));
        long pausedUsers = Math.max(0L, totalUsers - activeUsers);

        long dueUsers = monitoredUserMapper.selectCount(new LambdaQueryWrapper<MonitoredUserEntity>()
                .isNull(MonitoredUserEntity::getArchivedAt)
                .eq(MonitoredUserEntity::getIsActive, Boolean.TRUE)
                .le(MonitoredUserEntity::getNextPollAt, now));

        long totalTweets = tweetMapper.selectCount(null);
        long tweetsLast24h = tweetMapper.countFetchedAfter(since24h);

        long runsLast24h = pollingLogMapper.countSinceByStatus(since24h, null);
        long successRuns = pollingLogMapper.countSinceByStatus(since24h, PollRunStatusEnum.SUCCESS.getCode())
                + pollingLogMapper.countSinceByStatus(since24h, PollRunStatusEnum.PARTIAL.getCode());
        long failedRuns = pollingLogMapper.countSinceByStatus(since24h, PollRunStatusEnum.FAILED.getCode());

        double successRate = runsLast24h <= 0
                ? 100.0
                : Math.round((successRuns * 1000.0) / runsLast24h) / 10.0;

        return DashboardSummaryVO.builder()
                .generatedAt(now)
                .counts(DashboardSummaryVO.CountsSummary.builder()
                        .monitoredUsers(totalUsers)
                        .activeUsers(activeUsers)
                        .pausedUsers(pausedUsers)
                        .tweets(totalTweets)
                        .tweetsLast24h(tweetsLast24h)
                        .build())
                .polling(DashboardSummaryVO.PollingSummary.builder()
                        .runsLast24h(runsLast24h)
                        .successfulRunsLast24h(successRuns)
                        .failedRunsLast24h(failedRuns)
                        .successRate(successRate)
                        .dueUsers(dueUsers)
                        .build())
                .recentTweets(tweetService.listTweets(1, 5, null, null, null, null, null).getItems())
                .recentRuns(pollingLogService.listRecentRuns(40))
                .build();
    }
}
