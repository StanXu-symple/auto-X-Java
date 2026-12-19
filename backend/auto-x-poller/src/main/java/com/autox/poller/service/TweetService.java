package com.autox.poller.service;

import com.autox.common.vo.PaginatedVO;
import com.autox.poller.entity.TweetEntity;
import com.autox.poller.entity.TweetScreenshotEntity;
import com.autox.poller.vo.TweetVO;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

/**
 * 推文查询与原帖截图服务接口（面向接口编程）
 */
public interface TweetService {

    /** 按推文唯一标识创建截图任务，不覆盖已有截图或手动操作记录。 */
    void enqueueScreenshotIfAbsent(TweetEntity tweet, String username);

    /**
     * 分页检索采集推文列表
     */
    PaginatedVO<TweetVO> listTweets(int page,
                                    int pageSize,
                                    String tweetType,
                                    String search,
                                    Integer monitoredUserId,
                                    Instant postedAfter,
                                    Instant postedBefore);

    /**
     * 按 X 推文字符串 ID 获取单条推文详情
     */
    TweetVO getByTweetId(String tweetId);

    /**
     * 按 X 推文字符串 ID 获取实体（不存在则抛出 404）
     */
    TweetEntity getRequiredEntityByTweetId(String tweetId);

    /**
     * 按数据库自增主键获取实体（允许为空）
     */
    TweetEntity getEntityByDbId(Long id);

    /**
     * 按数据库主键批量查询推文列表
     */
    List<TweetEntity> listEntitiesByDbIds(List<Long> ids);

    /**
     * 查询某监听账号最近 N 条推文（供 AI 作者画像与创作上下文构建）
     */
    List<TweetEntity> listRecentByMonitoredUser(Integer monitoredUserId, int limit);

    /**
     * 按时间窗口查询匹配的推文列表（供 AI 监听任务预览与历史回填使用）
     */
    List<TweetEntity> listByUsersAndTimeRange(List<Integer> monitoredUserIds,
                                              String listenMode,
                                              Instant fromAt,
                                              Instant toAt,
                                              int limit);

    /**
     * 获取指定推文已完成的原帖截图本地文件路径
     */
    Path getScreenshotFilePath(String tweetId);

    /**
     * 查询指定推文的原帖截图记录（允许为空）
     */
    TweetScreenshotEntity getScreenshotRecord(String tweetId);

    /**
     * 手动请求或重试某条推文的原帖截图采集任务
     */
    TweetVO.TweetScreenshotVO enqueueOrRetryScreenshot(String tweetId);

    /**
     * 消费一条待执行的截图任务，通过 OpenFeign 调用独立 xhs-worker 执行器抓取并保存 PNG
     */
    boolean processNextDueScreenshot();
}
